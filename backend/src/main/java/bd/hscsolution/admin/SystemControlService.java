package bd.hscsolution.admin;

import bd.hscsolution.security.AuthPrincipal;
import bd.hscsolution.security.AuditService;

import java.lang.management.ManagementFactory;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import javax.sql.DataSource;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class SystemControlService {
    private final JdbcTemplate db;
    private final AtomicLong requests = new AtomicLong(), errors = new AtomicLong(), totalMs = new AtomicLong();
    private final AtomicInteger active = new AtomicInteger();
    private final Instant started = Instant.now();

    public SystemControlService(JdbcTemplate db) {
        this.db = db;
    }

    public void begin() {
        active.incrementAndGet();
    }

    public void end(long ms, int status) {
        requests.incrementAndGet();
        totalMs.addAndGet(ms);
        if (status >= 500) errors.incrementAndGet();
        active.decrementAndGet();
    }

    public void recordError(jakarta.servlet.http.HttpServletRequest req, Exception e) {
        try {
            var a = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
            java.util.UUID actor = null;
            if (a != null && a.getPrincipal() instanceof bd.hscsolution.security.AuthPrincipal p)
                actor = java.util.UUID.fromString(p.userId());
            db.update("insert into system_error_log(id,correlation_id,http_method,request_path,status_code,error_message,actor_user_id) values(?,?,?,?,500,?,?)", java.util.UUID.randomUUID(), req.getHeader("X-Correlation-Id"), req.getMethod(), req.getRequestURI(), e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage(), actor);
        } catch (Exception ignored) {
        }
    }

    public AdminSettingsDtos.HealthResponse health() {
        long dbMs = System.currentTimeMillis();
        String status = "UP";
        try {
            db.queryForObject("select 1", Integer.class);
        } catch (Exception e) {
            status = "DEGRADED";
        }
        dbMs = System.currentTimeMillis() - dbMs;
        long active15 = db.queryForObject("select count(distinct user_id) from analytics_event where event_time >= now()-interval '15 minutes'", Long.class);
        long req1 = requests.get();
        long err5 = errors.get();
        double avg = requests.get() == 0 ? 0.0 : ((double) totalMs.get() / requests.get());
        String uptime = java.time.Duration.between(started, Instant.now()).toString();
        return new AdminSettingsDtos.HealthResponse(status, uptime, active15, req1, err5, Math.round(avg * 100.0) / 100.0, dbMs, requests.get());
    }

    public AdminSettingsDtos.MaintenanceResponse maintenance() {
        Boolean enabled = db.query("select enabled from feature_flag where code='MAINTENANCE_MODE'", rs -> {
            if (!rs.next()) return false;
            return rs.getBoolean(1);
        });
        String msg = db.query("select setting_value->>'message' from system_setting where setting_key='maintenance_message'", rs -> {
            if (!rs.next()) return "System maintenance is in progress.";
            String x = rs.getString(1);
            return x == null ? "System maintenance is in progress." : x;
        });
        return new AdminSettingsDtos.MaintenanceResponse(Boolean.TRUE.equals(enabled), msg);
    }

    public void setMaintenance(boolean enabled, String message, UUID actor) {
        db.update("insert into feature_flag(code,enabled,description,updated_by,updated_at) values('MAINTENANCE_MODE',?,?,?,now()) on conflict(code) do update set enabled=excluded.enabled,updated_by=excluded.updated_by,updated_at=now()", enabled, "Temporarily restrict non-admin traffic", actor);
        db.update("insert into system_setting(setting_key,setting_value,updated_by,updated_at) values('maintenance_message',jsonb_build_object('message',?),?,now()) on conflict(setting_key) do update set setting_value=excluded.setting_value,updated_by=excluded.updated_by,updated_at=now()", message == null || message.isBlank() ? "System maintenance is in progress." : message, actor);
    }
}
