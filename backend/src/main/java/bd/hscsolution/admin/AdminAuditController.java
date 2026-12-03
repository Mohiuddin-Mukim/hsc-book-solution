package bd.hscsolution.admin;

import java.util.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/audit")
public class AdminAuditController {
    private final JdbcTemplate db;

    public AdminAuditController(JdbcTemplate d) {
        db = d;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('PERM_AUDIT_READ')")
    public List<AdminSettingsDtos.AuditRow> list(@RequestParam(defaultValue = "100") int limit) {
        int n = Math.min(Math.max(limit, 1), 500);
        return db.query("select a.id,u.email,a.action,a.entity_type,a.entity_id,a.correlation_id,a.before_data::text,a.after_data::text,a.created_at from audit_log a left join app_user u on u.id=a.actor_user_id order by a.created_at desc limit ?", (rs, i) -> new AdminSettingsDtos.AuditRow(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3), rs.getString(4), rs.getObject(5, UUID.class), rs.getString(6), rs.getString(7), rs.getString(8), rs.getObject(9, java.time.OffsetDateTime.class)), n);
    }
}
