package bd.hscsolution.student.device;

import java.util.List;

public final class DeviceModels {
    private DeviceModels() {}
    public record Device(String id, String deviceName, String platform, String appVersion,
                         String status, String firstRegisteredAt, String lastSeenAt, boolean current) {}
    public record Policy(int maxActiveDevices, int userResetLimit, int resetWindowDays, String updatedAt) {}
    public record SignOutOthers(int revokedSessionCount, String message) {}
    public record AdminDevice(String deviceId, String userId, String email, String displayName,
                              String deviceName, String platform, String appVersion, String status,
                              String firstRegisteredAt, String lastSeenAt) {}
}
