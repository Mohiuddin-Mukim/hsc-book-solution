package bd.hscsolution.admin;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/audit")
public class AdminAuditController {
    private final JdbcTemplate db;
    public AdminAuditController(JdbcTemplate db) { this.db = db; }

    @GetMapping
    @PreAuthorize("hasAuthority('PERM_AUDIT_READ')")
    public List<Map<String,Object>> list(@RequestParam(defaultValue="100") int limit,
                                         @RequestParam(required=false) String action,
                                         @RequestParam(required=false) String entityType) {
        int n=Math.min(Math.max(limit,1),500);
        return db.query("""
          select a.id,u.email actor_email,u.display_name actor_name,
                 coalesce(array_agg(distinct r.code) filter(where r.code is not null),'{}') actor_roles,
                 a.action,a.entity_type,a.entity_id,a.correlation_id,
                 a.before_data::text before_data,a.after_data::text after_data,a.created_at
          from audit_log a left join app_user u on u.id=a.actor_user_id
          left join user_role ur on ur.user_id=u.id left join role r on r.id=ur.role_id
          where (?::text is null or a.action=?::text)
            and (?::text is null or a.entity_type=?::text)
          group by a.id,u.email,u.display_name
          order by a.created_at desc limit ?
          """,(rs,i)->{
            Map<String,Object> m=new LinkedHashMap<>();m.put("id",rs.getObject("id"));
            m.put("actorEmail",rs.getString("actor_email"));m.put("actorName",rs.getString("actor_name"));
            m.put("actorRoles",rs.getArray("actor_roles").getArray());m.put("action",rs.getString("action"));
            m.put("entityType",rs.getString("entity_type"));m.put("entityId",rs.getObject("entity_id"));
            m.put("correlationId",rs.getString("correlation_id"));m.put("beforeData",rs.getString("before_data"));
            m.put("afterData",rs.getString("after_data"));m.put("createdAt",rs.getObject("created_at"));return m;
          },blank(action),blank(action),blank(entityType),blank(entityType),n);
    }
    private String blank(String s){return s==null||s.isBlank()?null:s.trim();}
}
