package bd.hscsolution.security;

import jakarta.transaction.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.util.*;

@Service
public class DeviceService {
    private final JdbcTemplate db;
    private final AuditService audit;

    public DeviceService(JdbcTemplate db, AuditService audit) {
        this.db = db;
        this.audit = audit;
    }

    @Transactional
    public UUID registerForLogin(UUID userId, DeviceDtos.LoginDeviceRequest req) {
        String keyHash = sha256(req.deviceId().trim());
        // Serialize registrations for the same account so concurrent first-time
        // logins cannot both observe a free device slot.
        db.queryForObject("select id from app_user where id=? for update", UUID.class, userId);

        Optional<UUID> existing = db.query(
                "select id from device where user_id=? and device_key_hash=?",
                (rs, i) -> rs.getObject(1, UUID.class), userId, keyHash).stream().findFirst();

        if (existing.isPresent()) {
            UUID id = existing.get();
            db.update("update device set device_name=?,platform=?,app_version=?,status='ACTIVE',last_seen_at=now(),last_registered_at=coalesce(last_registered_at,now()) where id=?",
                    safe(req.deviceName(), "Android device"), req.platform(), safe(req.appVersion(), "unknown"), id);
            return id;
        }

        int max = policy().maxActiveDevices();
        Integer active = db.queryForObject("select count(*) from device where user_id=? and status='ACTIVE'",
                Integer.class, userId);
        if (active != null && active >= max) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "DEVICE_LIMIT_REACHED: Your account already has the maximum number of active devices. Open Account → Devices to sign out another device, or contact support.");
        }

        UUID id = UUID.randomUUID();
        db.update("insert into device(id,user_id,device_name,platform,app_version,last_seen_at,status,created_at,last_registered_at,device_key_hash) values(?,?,?,?,?,now(),'ACTIVE',now(),now(),?)",
                id, userId, safe(req.deviceName(), "Android device"), req.platform(),
                safe(req.appVersion(), "unknown"), keyHash);
        audit.record(userId, "DEVICE_REGISTERED", "DEVICE", id, null,
                Map.of("platform", req.platform(), "appVersion", safe(req.appVersion(), "unknown")));
        return id;
    }

    @Transactional
    public void touch(UUID deviceId) {
        db.update("update device set last_seen_at=now() where id=? and status='ACTIVE'", deviceId);
    }

    @Transactional
    public void revokeRefreshTokensForDevice(UUID deviceId) {
        db.update("update refresh_token set revoked_at=coalesce(revoked_at,now()) where device_id=? and revoked_at is null", deviceId);
    }

    public UUID resolveDeviceId(UUID userId, String rawDeviceId) {
        if (rawDeviceId == null || rawDeviceId.isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "X-Device-Id is required");
        String hash = sha256(rawDeviceId.trim());
        return db.query("select id from device where user_id=? and device_key_hash=? and status='ACTIVE'",
                (rs,i)->rs.getObject(1,UUID.class), userId, hash).stream().findFirst().orElseThrow(() ->
                new ResponseStatusException(HttpStatus.BAD_REQUEST, "Current device is not registered"));
    }

    public List<DeviceDtos.DeviceResponse> listForUser(UUID userId, UUID currentDeviceId) {
        return db.query(
                "select id,device_name,platform,app_version,status,created_at,last_seen_at from device where user_id=? order by status asc,last_seen_at desc nulls last",
                (rs,i) -> new DeviceDtos.DeviceResponse(
                        rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getString(4),
                        rs.getString(5),toString(rs.getObject(6,OffsetDateTime.class)),
                        toString(rs.getObject(7,OffsetDateTime.class)),
                        Objects.equals(rs.getObject(1,UUID.class), currentDeviceId)), userId);
    }

    public DeviceDtos.DevicePolicyResponse policy() {
        return db.queryForObject("select max_active_devices,user_reset_limit,reset_window_days,updated_at from device_policy where id=1",
                (rs,i) -> new DeviceDtos.DevicePolicyResponse(rs.getInt(1),rs.getInt(2),rs.getInt(3),
                        toString(rs.getObject(4,OffsetDateTime.class))));
    }

    @Transactional
    public DeviceDtos.SignOutOthersResponse signOutOthersChecked(UUID userId, UUID currentDeviceId) {
        db.queryForObject("select id from app_user where id=? for update", UUID.class, userId);
        int limit = policy().userResetLimit();
        int window = policy().resetWindowDays();
        Integer used = db.queryForObject(
                "select count(*) from device_reset_event where user_id=? and action='USER_SIGN_OUT_OTHERS' and created_at>=now()-(? * interval '1 day')",
                Integer.class, userId, window);
        if (limit == 0 || (used != null && used >= limit))
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Device reset limit reached. Please contact support.");

        int revoked = db.update(
                "update refresh_token set revoked_at=coalesce(revoked_at,now()) where device_id in (select id from device where user_id=? and id<>?) and revoked_at is null",
                userId, currentDeviceId);
        db.update("insert into device_reset_event(user_id,actor_user_id,device_id,action,reason) values(?,?,?,?,?)",
                userId,userId,currentDeviceId,"USER_SIGN_OUT_OTHERS","User signed out other active device sessions.");
        audit.record(userId, "USER_SIGN_OUT_OTHERS", "DEVICE", currentDeviceId, null,
                Map.of("revokedSessionCount", revoked));
        return new DeviceDtos.SignOutOthersResponse(revoked, "Other device sessions have been signed out.");
    }

    @Transactional
    public void adminReset(UUID actorId, UUID deviceId, String reason) {
        DeviceRow d = db.query(
                "select id,user_id,status from device where id=? for update",
                (rs,i)->new DeviceRow(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getString(3)),
                deviceId).stream().findFirst().orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND,"Device not found"));

        db.update("update refresh_token set revoked_at=coalesce(revoked_at,now()) where device_id=? and revoked_at is null", deviceId);
        db.update("update device set status='REVOKED',last_seen_at=now() where id=?", deviceId);
        db.update("insert into device_reset_event(user_id,actor_user_id,device_id,action,reason) values(?,?,?,?,?)",
                d.userId(),actorId,deviceId,"ADMIN_RESET_DEVICE",reason.trim());
        audit.record(actorId, "DEVICE_RESET", "DEVICE", deviceId,
                Map.of("status", d.status()), Map.of("status", "REVOKED", "reason", reason.trim()));
    }

    public List<DeviceDtos.AdminDeviceResponse> adminDevices(String query, int page, int size) {
        int safePage=Math.max(0,page), safeSize=Math.min(100,Math.max(1,size)), offset=safePage*safeSize;
        String q=query==null?"":query.trim().toLowerCase(Locale.ROOT);
        return db.query(
                "select d.id,d.user_id,u.email,u.display_name,d.device_name,d.platform,d.app_version,d.status,d.created_at,d.last_seen_at " +
                "from device d join app_user u on u.id=d.user_id " +
                "where (?='' or lower(u.email) like '%'||?||'%' or lower(coalesce(u.display_name,'')) like '%'||?||'%') " +
                "order by d.last_seen_at desc nulls last offset ? limit ?",
                (rs,i)->new DeviceDtos.AdminDeviceResponse(
                        rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getString(3),rs.getString(4),
                        rs.getString(5),rs.getString(6),rs.getString(7),rs.getString(8),
                        toString(rs.getObject(9,OffsetDateTime.class)),toString(rs.getObject(10,OffsetDateTime.class))),
                q,q,q,offset,safeSize);
    }

    @Transactional
    public void updatePolicy(UUID actor, DeviceDtos.DevicePolicyRequest req) {
        db.update("update device_policy set max_active_devices=?,user_reset_limit=?,reset_window_days=?,updated_by=?,updated_at=now() where id=1",
                req.maxActiveDevices(),req.userResetLimit(),req.resetWindowDays(),actor);
        audit.record(actor,"DEVICE_POLICY_UPDATE","DEVICE_POLICY",null,null,
                Map.of("maxActiveDevices",req.maxActiveDevices(),"userResetLimit",req.userResetLimit(),
                        "resetWindowDays",req.resetWindowDays()));
    }

    private record DeviceRow(UUID id,UUID userId,String status) {}
    private static String safe(String s,String fallback){return s==null||s.isBlank()?fallback:s.trim();}
    private static String toString(OffsetDateTime x){return x==null?null:x.toString();}
    private static String sha256(String s){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));}
        catch(Exception e){throw new IllegalStateException(e);}
    }
}
