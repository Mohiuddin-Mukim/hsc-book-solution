package bd.hscsolution.admin;

import bd.hscsolution.security.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

@RestController
@RequestMapping("/api/v1/admin/users")
public class AdminUserController {
    private static final Set<String> MANAGED_ROLES = Set.of("SUPER_ADMIN", "ADMIN", "MODERATOR", "CONTENT_EDITOR");
    private final JdbcTemplate db;
    private final AuditService audit;
    private final PasswordEncoder encoder;

    public AdminUserController(JdbcTemplate db, AuditService audit, PasswordEncoder encoder) {
        this.db = db; this.audit = audit; this.encoder = encoder;
    }

    public record RoleRequest(@NotEmpty List<@NotBlank String> roles) {}
    public record CreateStaffRequest(@NotBlank @Email @Size(max=320) String email,
                                     @NotBlank @Size(min=12,max=128) String password,
                                     @NotBlank @Size(max=160) String displayName,
                                     @NotEmpty List<@NotBlank String> roles) {}

    @GetMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public List<Map<String,Object>> list() {
        return db.query("""
            select u.id,u.email,u.display_name,u.status,u.created_at,
                   coalesce(array_agg(r.code order by r.code) filter (where r.code is not null), '{}') roles
            from app_user u left join user_role ur on ur.user_id=u.id
            left join role r on r.id=ur.role_id
            where r.code in ('SUPER_ADMIN','ADMIN','MODERATOR','CONTENT_EDITOR') or r.code is null
            group by u.id order by u.created_at desc limit 500
            """, (rs,i) -> {
                Map<String,Object> m=new LinkedHashMap<>(); m.put("id",rs.getObject("id"));
                m.put("email",rs.getString("email")); m.put("displayName",rs.getString("display_name"));
                m.put("status",rs.getString("status")); m.put("createdAt",rs.getObject("created_at"));
                m.put("roles",rs.getArray("roles").getArray()); return m;
            });
    }

    @PostMapping
    @Transactional
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public Map<String,Object> create(@Valid @RequestBody CreateStaffRequest req,
                                     @AuthenticationPrincipal AuthPrincipal actor) {
        List<String> roles = normalizeRoles(req.roles());
        String email=req.email().trim().toLowerCase(Locale.ROOT);
        Boolean exists=db.queryForObject("select exists(select 1 from app_user where lower(email)=?)",Boolean.class,email);
        if(Boolean.TRUE.equals(exists)) throw new ResponseStatusException(HttpStatus.CONFLICT,"Email is already registered");
        UUID id=UUID.randomUUID();
        // preferred_version must be BANGLA_VERSION or ENGLISH_VERSION
        // DB default 'bn' violates app_user_preferred_version_check
        db.update("""
        insert into app_user(id,email,password_hash,display_name,preferred_version,status,email_verified)
        values(?,?,?,?, 'BANGLA_VERSION', 'ACTIVE', true)
        """,
                id, email, encoder.encode(req.password()), req.displayName().trim());
        for(String code:roles){
            UUID roleId=db.query("select id from role where code=?",rs->rs.next()?rs.getObject(1,UUID.class):null,code);
            if(roleId==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unknown role: "+code);
            db.update("insert into user_role(user_id,role_id) values(?,?)",id,roleId);
        }
        audit.record(UUID.fromString(actor.userId()),"USER_CREATE","APP_USER",id,null,Map.of("email",email,"roles",roles));
        return Map.of("id",id,"email",email,"displayName",req.displayName().trim(),"roles",roles,"status","ACTIVE");
    }

    @PutMapping("/{userId}/roles")
    @Transactional
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public Map<String,Object> setRoles(@PathVariable UUID userId,@Valid @RequestBody RoleRequest req,
                                       @AuthenticationPrincipal AuthPrincipal actor) {
        if(!Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from app_user where id=?)",Boolean.class,userId)))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,"User not found");
        List<String> roles=normalizeRoles(req.roles());
        List<String> before=db.query("select r.code from role r join user_role ur on ur.role_id=r.id where ur.user_id=? order by r.code",(rs,i)->rs.getString(1),userId);
        if(before.contains("SUPER_ADMIN") && !roles.contains("SUPER_ADMIN")) {
            Integer otherSuperAdmins=db.queryForObject("select count(distinct ur.user_id) from user_role ur join role r on r.id=ur.role_id where r.code='SUPER_ADMIN' and ur.user_id<>?",Integer.class,userId);
            if(otherSuperAdmins==null || otherSuperAdmins<1) throw new ResponseStatusException(HttpStatus.CONFLICT,"Cannot remove the last Super Admin");
        }
        db.update("delete from user_role where user_id=?",userId);
        for(String code:roles){
            UUID roleId=db.query("select id from role where code=?",rs->rs.next()?rs.getObject(1,UUID.class):null,code);
            if(roleId==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unknown role: "+code);
            db.update("insert into user_role(user_id,role_id) values(?,?)",userId,roleId);
        }
        audit.record(UUID.fromString(actor.userId()),"ROLE_CHANGE","APP_USER",userId,Map.of("roles",before),Map.of("roles",roles));
        return Map.of("userId",userId,"roles",roles);
    }

    @PostMapping("/{userId}/devices/{deviceId}/reset")
    @PreAuthorize("hasAuthority('PERM_DEVICE_RESET')")
    public Map<String,Object> resetDevice(@PathVariable UUID userId,@PathVariable UUID deviceId,@AuthenticationPrincipal AuthPrincipal actor){
        int n=db.update("update device set status='REVOKED' where id=? and user_id=?",deviceId,userId);
        if(n==0)throw new IllegalArgumentException("Device not found");
        db.update("update refresh_token set revoked_at=coalesce(revoked_at,now()) where device_id=?",deviceId);
        audit.record(UUID.fromString(actor.userId()),"DEVICE_RESET","DEVICE",deviceId,Map.of("userId",userId.toString()),Map.of("status","REVOKED"));
        return Map.of("deviceId",deviceId,"status","REVOKED");
    }

    private List<String> normalizeRoles(List<String> requested) {
        List<String> roles=requested.stream().map(x->x.trim().toUpperCase(Locale.ROOT)).distinct().toList();
        if(roles.isEmpty() || !MANAGED_ROLES.containsAll(roles))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Allowed staff roles: SUPER_ADMIN, ADMIN, MODERATOR, CONTENT_EDITOR");
        return roles;
    }
}
