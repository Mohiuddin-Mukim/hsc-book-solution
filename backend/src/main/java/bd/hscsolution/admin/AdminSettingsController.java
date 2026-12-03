package bd.hscsolution.admin;

import bd.hscsolution.security.*;
import jakarta.validation.Valid;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/settings")
public class AdminSettingsController {
  private final JdbcTemplate db; private final AuditService audit; private final SystemControlService control;
  public AdminSettingsController(JdbcTemplate db, AuditService audit, SystemControlService control){this.db=db;this.audit=audit;this.control=control;}
  private UUID actor(AuthPrincipal p){return UUID.fromString(p.userId());}

  @GetMapping("/roles") @PreAuthorize("hasAuthority('PERM_SETTINGS_READ') or hasAuthority('PERM_ROLE_MANAGE')")
  public List<AdminSettingsDtos.RoleInfo> roles(){return db.query("select r.code,r.name,coalesce(string_agg(p.code,',' order by p.code),'') from role r left join role_permission rp on rp.role_id=r.id left join permission p on p.id=rp.permission_id group by r.id,r.code,r.name order by r.code",(rs,i)->new AdminSettingsDtos.RoleInfo(rs.getString(1),rs.getString(2),rs.getString(3).isBlank()?List.of():List.of(rs.getString(3).split(","))));}

  @GetMapping("/permissions") @PreAuthorize("hasAuthority('PERM_SETTINGS_READ') or hasAuthority('PERM_ROLE_MANAGE')")
  public List<AdminSettingsDtos.PermissionInfo> permissions(){return db.query("select code,name from permission order by code",(rs,i)->new AdminSettingsDtos.PermissionInfo(rs.getString(1),rs.getString(2)));}

  @PutMapping("/roles/{roleCode}/permissions") @PreAuthorize("hasAuthority('PERM_ROLE_MANAGE')")
  public AdminSettingsDtos.RoleInfo setRolePermissions(@PathVariable String roleCode,@Valid @RequestBody AdminSettingsDtos.RolePermissionsRequest req,@AuthenticationPrincipal AuthPrincipal p){
    if("SUPER_ADMIN".equals(roleCode) && !db.queryForObject("select count(*) from user_role ur join role r on r.id=ur.role_id where r.code='SUPER_ADMIN' and ur.user_id=?",Integer.class,actor(p)).equals(1)) throw new IllegalArgumentException("Super Admin protection rule blocked this change");
    UUID roleId=db.queryForObject("select id from role where code=?",UUID.class,roleCode);
    if(roleId==null) throw new IllegalArgumentException("Role not found");
    db.update("delete from role_permission where role_id=?",roleId);
    for(String code:req.permissions()){UUID pid=db.query("select id from permission where code=?",rs->{if(!rs.next())return null;return rs.getObject(1,UUID.class);},code);if(pid==null)throw new IllegalArgumentException("Unknown permission: "+code);db.update("insert into role_permission(role_id,permission_id) values(?,?)",roleId,pid);}
    audit.record(actor(p),"ROLE_PERMISSIONS_UPDATE","ROLE",roleId,null,Map.of("role",roleCode,"permissions",req.permissions()));
    return roles().stream().filter(x->x.code().equals(roleCode)).findFirst().orElseThrow();
  }

  @GetMapping("/flags") @PreAuthorize("hasAuthority('PERM_SETTINGS_READ') or hasAuthority('PERM_FEATURE_FLAG_MANAGE')")
  public List<AdminSettingsDtos.FeatureFlagResponse> flags(){return db.query("select code,enabled,description,updated_at from feature_flag order by code",(rs,i)->new AdminSettingsDtos.FeatureFlagResponse(rs.getString(1),rs.getBoolean(2),rs.getString(3),rs.getObject(4,OffsetDateTime.class)));}
  @PutMapping("/flags/{code}") @PreAuthorize("hasAuthority('PERM_FEATURE_FLAG_MANAGE')")
  public AdminSettingsDtos.FeatureFlagResponse flag(@PathVariable String code,@Valid @RequestBody AdminSettingsDtos.FeatureFlagRequest r,@AuthenticationPrincipal AuthPrincipal p){int n=db.update("update feature_flag set enabled=?,description=?,updated_by=?,updated_at=now() where code=?",r.enabled(),r.description(),actor(p),code);if(n==0)throw new IllegalArgumentException("Feature flag not found");audit.record(actor(p),"FEATURE_FLAG_UPDATE","FEATURE_FLAG",null,null,Map.of("code",code,"enabled",r.enabled()));return flags().stream().filter(x->x.code().equals(code)).findFirst().orElseThrow();}

  @GetMapping("/rate-limits") @PreAuthorize("hasAuthority('PERM_SETTINGS_READ') or hasAuthority('PERM_RATE_LIMIT_MANAGE')")
  public List<AdminSettingsDtos.RateLimitResponse> rateLimits(){return db.query("select scope,requests,window_seconds,enabled from api_rate_limit_config order by scope",(rs,i)->new AdminSettingsDtos.RateLimitResponse(rs.getString(1),rs.getInt(2),rs.getInt(3),rs.getBoolean(4)));}
  @PutMapping("/rate-limits/{scope}") @PreAuthorize("hasAuthority('PERM_RATE_LIMIT_MANAGE')")
  public AdminSettingsDtos.RateLimitResponse rate(@PathVariable String scope,@Valid @RequestBody AdminSettingsDtos.RateLimitRequest r,@AuthenticationPrincipal AuthPrincipal p){db.update("insert into api_rate_limit_config(scope,requests,window_seconds,enabled,updated_by,updated_at) values(?,?,?,?,?,now()) on conflict(scope) do update set requests=excluded.requests,window_seconds=excluded.window_seconds,enabled=excluded.enabled,updated_by=excluded.updated_by,updated_at=now()",scope,r.requests(),r.windowSeconds(),r.enabled(),actor(p));audit.record(actor(p),"RATE_LIMIT_UPDATE","RATE_LIMIT",null,null,Map.of("scope",scope,"requests",r.requests(),"windowSeconds",r.windowSeconds(),"enabled",r.enabled()));return rateLimits().stream().filter(x->x.scope().equals(scope)).findFirst().orElseThrow();}

  @GetMapping("/maintenance") @PreAuthorize("hasAuthority('PERM_SETTINGS_READ') or hasAuthority('PERM_SYSTEM_MAINTENANCE')") public AdminSettingsDtos.MaintenanceResponse maintenance(){return control.maintenance();}
  @PutMapping("/maintenance") @PreAuthorize("hasAuthority('PERM_SYSTEM_MAINTENANCE')") public AdminSettingsDtos.MaintenanceResponse maintenance(@Valid @RequestBody AdminSettingsDtos.MaintenanceRequest r,@AuthenticationPrincipal AuthPrincipal p){control.setMaintenance(r.enabled(),r.message(),actor(p));audit.record(actor(p),"MAINTENANCE_MODE_UPDATE","SYSTEM",null,null,Map.of("enabled",r.enabled(),"message",r.message()));return control.maintenance();}

  @GetMapping("/health") @PreAuthorize("hasAuthority('PERM_SYSTEM_HEALTH_READ')") public AdminSettingsDtos.HealthResponse health(){return control.health();}
  @GetMapping("/errors") @PreAuthorize("hasAuthority('PERM_SYSTEM_HEALTH_READ')") public List<AdminSettingsDtos.ErrorLogResponse> errors(@RequestParam(defaultValue="50") int limit){int n=Math.min(Math.max(limit,1),200);return db.query("select id,correlation_id,http_method,request_path,status_code,error_message,actor_user_id,created_at from system_error_log order by created_at desc limit ?",(rs,i)->new AdminSettingsDtos.ErrorLogResponse(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getString(4),rs.getInt(5),rs.getString(6),rs.getObject(7,UUID.class)==null?null:rs.getObject(7,UUID.class).toString(),rs.getObject(8,OffsetDateTime.class)),n);}


}
