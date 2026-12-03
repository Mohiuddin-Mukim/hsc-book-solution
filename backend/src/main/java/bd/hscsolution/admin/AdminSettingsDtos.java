package bd.hscsolution.admin;

import jakarta.validation.constraints.*;
import java.time.OffsetDateTime;
import java.util.*;

public final class AdminSettingsDtos {
  private AdminSettingsDtos() {}
  public record RoleInfo(String code,String name,List<String> permissions) {}
  public record PermissionInfo(String code,String name) {}
  public record RolePermissionsRequest(@NotEmpty List<String> permissions) {}
  public record FeatureFlagResponse(String code,boolean enabled,String description,OffsetDateTime updatedAt) {}
  public record FeatureFlagRequest(boolean enabled,@Size(max=300) String description) {}
  public record RateLimitResponse(String scope,int requests,int windowSeconds,boolean enabled) {}
  public record RateLimitRequest(@Positive int requests,@Positive int windowSeconds,boolean enabled) {}
  public record MaintenanceResponse(boolean enabled,String message) {}
  public record MaintenanceRequest(boolean enabled,@Size(max=500) String message) {}
  public record HealthResponse(String status,String uptime, long activeUsers15m,long requests1m,long errors5m,double avgResponseMs,long dbLatencyMs,long totalRequests) {}
  public record ErrorLogResponse(UUID id,String correlationId,String method,String path,int status,String message,String actorUserId,OffsetDateTime createdAt) {}
  public record AuditRow(UUID id,String actorEmail,String action,String entityType,UUID entityId,String correlationId,String beforeData,String afterData,OffsetDateTime createdAt) {}
}
