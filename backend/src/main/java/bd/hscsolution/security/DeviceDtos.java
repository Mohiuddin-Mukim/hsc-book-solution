package bd.hscsolution.security;

import jakarta.validation.constraints.*;
import java.util.List;
import java.util.UUID;

public final class DeviceDtos {
    private DeviceDtos() {}

    public record LoginDeviceRequest(
            @NotBlank @Size(min = 20, max = 128) String deviceId,
            @Size(max = 120) String deviceName,
            @NotBlank @Pattern(regexp = "ANDROID", message = "Only ANDROID is supported for app device registration") String platform,
            @Size(max = 40) String appVersion) {}

    public record DeviceResponse(UUID id, String deviceName, String platform, String appVersion,
                                  String status, String firstRegisteredAt, String lastSeenAt,
                                  boolean current) {}

    public record DevicePolicyResponse(int maxActiveDevices, int userResetLimit,
                                        int resetWindowDays, String updatedAt) {}

    public record DevicePolicyRequest(
            @Min(1) @Max(10) int maxActiveDevices,
            @Min(0) @Max(20) int userResetLimit,
            @Min(1) @Max(365) int resetWindowDays) {}

    public record AdminDeviceResponse(UUID deviceId, UUID userId, String email, String displayName,
                                      String deviceName, String platform, String appVersion,
                                      String status, String firstRegisteredAt, String lastSeenAt) {}

    public record DeviceResetRequest(@NotBlank @Size(min = 5, max = 500) String reason) {}

    public record UserDeviceSummary(UUID userId, String email, String displayName,
                                    int activeDeviceCount, int maxActiveDevices,
                                    List<DeviceResponse> devices) {}

    public record SignOutOthersResponse(int revokedSessionCount, String message) {}
}
