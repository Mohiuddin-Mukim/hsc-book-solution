package bd.hscsolution.security;

import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class DeviceController {
    private final DeviceService devices;

    public DeviceController(DeviceService devices) { this.devices = devices; }

    @GetMapping("/student/devices")
    @PreAuthorize("hasRole('STUDENT')")
    public List<DeviceDtos.DeviceResponse> myDevices(@AuthenticationPrincipal AuthPrincipal p,
                                                      @RequestHeader(value="X-Device-Id", required=false) String current) {
        return devices.listForUser(UUID.fromString(p.userId()), current == null ? null : currentDeviceId(p.userId(), current));
    }

    @GetMapping("/student/device-policy")
    @PreAuthorize("hasRole('STUDENT')")
    public DeviceDtos.DevicePolicyResponse policy() { return devices.policy(); }

    @PostMapping("/student/devices/sign-out-others")
    @PreAuthorize("hasRole('STUDENT')")
    public DeviceDtos.SignOutOthersResponse signOutOthers(
            @AuthenticationPrincipal AuthPrincipal p,
            @RequestHeader("X-Device-Id") String deviceId) {
        return devices.signOutOthersChecked(UUID.fromString(p.userId()), currentDeviceId(p.userId(), deviceId));
    }

    @GetMapping("/admin/devices")
    @PreAuthorize("hasAuthority('PERM_DEVICE_RESET')")
    public List<DeviceDtos.AdminDeviceResponse> adminDevices(
            @RequestParam(defaultValue="") String q,
            @RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="50") int size) {
        return devices.adminDevices(q,page,size);
    }

    @PostMapping("/admin/devices/{id}/reset")
    @PreAuthorize("hasAuthority('PERM_DEVICE_RESET')")
    public Map<String, String> reset(@PathVariable UUID id,
                                     @Valid @RequestBody DeviceDtos.DeviceResetRequest req,
                                     @AuthenticationPrincipal AuthPrincipal p) {
        devices.adminReset(UUID.fromString(p.userId()), id, req.reason());
        return Map.of("status", "RESET");
    }

    @GetMapping("/admin/device-policy")
    @PreAuthorize("hasAuthority('PERM_DEVICE_RESET')")
    public DeviceDtos.DevicePolicyResponse adminPolicy() { return devices.policy(); }

    @PutMapping("/admin/device-policy")
    @PreAuthorize("hasAuthority('PERM_DEVICE_RESET')")
    public DeviceDtos.DevicePolicyResponse updatePolicy(
            @Valid @RequestBody DeviceDtos.DevicePolicyRequest req,
            @AuthenticationPrincipal AuthPrincipal p) {
        devices.updatePolicy(UUID.fromString(p.userId()), req);
        return devices.policy();
    }

    private UUID currentDeviceId(String userId, String key) {
        return devices.resolveDeviceId(UUID.fromString(userId), key);
    }
}
