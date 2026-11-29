import { rawJson } from "./http";

export type Device = {
  deviceId: string; userId: string; email: string; displayName: string;
  deviceName: string; platform: string; appVersion: string; status: string;
  firstRegisteredAt: string; lastSeenAt: string;
};

export type DevicePolicy = {
  maxActiveDevices: number; userResetLimit: number; resetWindowDays: number; updatedAt: string;
};

export async function adminDevices(q="", page=0, size=50) {
  return rawJson<Device[]>(`/admin/devices?q=${encodeURIComponent(q)}&page=${page}&size=${size}`);
}
export async function resetDevice(id:string, reason:string) {
  return rawJson<{status:string}>(`/admin/devices/${id}/reset`, {
    method:"POST", body:JSON.stringify({reason})
  });
}
export async function devicePolicy() { return rawJson<DevicePolicy>("/admin/device-policy"); }
export async function updateDevicePolicy(pick:Omit<DevicePolicy,"updatedAt">) {
  return rawJson<DevicePolicy>("/admin/device-policy", {method:"PUT",body:JSON.stringify(pick)});
}
