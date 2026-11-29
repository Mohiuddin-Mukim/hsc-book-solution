# Phase 14 — Device/session policy

## Product policy implemented

- Android registration uses a random app-generated installation ID. It is stored locally and is not derived from IMEI, MAC address, Android ID, advertising ID, serial number, SIM data, contacts, or location.
- Default maximum active devices: **2**. The limit is stored in `device_policy` and can be changed by an authorized support/admin user.
- A repeated login from the same installation reuses its existing server device record.
- A new installation consumes one active-device slot.
- If the limit is reached, Android login returns HTTP 409 with a user-readable `DEVICE_LIMIT_REACHED` message.
- User can sign out other sessions from **Account & devices**. This is limited by `user_reset_limit` inside `reset_window_days`.
- Support/admin can revoke a specific device. Every reset requires an audit reason and `PERM_DEVICE_RESET`.
- Revoking a device revokes its refresh tokens. Existing access JWTs remain usable only until their normal short lifetime (15 minutes by default); after that, a new login is required.
- Logout revokes the current refresh token.
- Reinstall creates a new random installation ID. If old device slots remain active, the user can sign out another session or contact support.
- Lost phone / compromised account: use **Sign out other devices** if the user can sign in; otherwise support uses an audited device reset.
- Account recovery: password recovery is outside this phase; support may revoke affected device sessions after verifying the account through the project's approved recovery process.
- Offline downloads: device policy does not silently delete local files. When the app is online and syncs, the existing Phase 12 entitlement checks continue to control new downloads. A revoked device cannot refresh its authenticated session, so it cannot obtain new server manifests after its access token expires. Existing local files remain governed by the existing offline entitlement/expiry rules.
- The policy is intentionally transparent and configurable.

## API

Student:
- `GET /api/v1/student/devices`
- `GET /api/v1/student/device-policy`
- `POST /api/v1/student/devices/sign-out-others`

Admin/support:
- `GET /api/v1/admin/devices?q=&page=0&size=50`
- `POST /api/v1/admin/devices/{deviceId}/reset`
- `GET /api/v1/admin/device-policy`
- `PUT /api/v1/admin/device-policy`

Admin reset body:
```json
{"reason":"Lost phone / compromised account — reset requested by support."}
```

## Concurrency rule

Android login calls `registerForLogin()` inside the same database transaction as authentication/session creation. The service locks the user's `app_user` row with `FOR UPDATE` before counting active devices. Therefore two simultaneous first-time registrations cannot both observe the same free slot and exceed `max_active_devices`.

## Required verification

1. Existing student login still works.
2. First Android installation registers one device.
3. Repeated login from the same installation does not create a second device.
4. A second installation registers until the configured limit.
5. Concurrent third-installation attempts produce at most one new device; the other request receives `DEVICE_LIMIT_REACHED`.
6. User's **Sign out other devices** revokes other refresh sessions and is audit logged.
7. Reset-limit enforcement returns 429 after the configured limit within the configured window.
8. Support/Admin with `PERM_DEVICE_RESET` can reset one device and must provide a reason.
9. A student/support user without `PERM_DEVICE_RESET` receives 403 from admin reset/list endpoints.
10. After admin reset, refresh from the revoked device fails; the short-lived access token is not extended.
11. Re-login from a revoked installation is allowed only if the policy slot is available; registration reactivates the same installation record.
12. Admin policy changes affect future registrations immediately.
13. Existing Phase 12 offline behavior is unchanged.
