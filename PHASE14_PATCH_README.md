# Phase 14 Device/Session Policy Patch

Base project:
phase 0-13 android and backend(2).zip

Apply this patch to the current Phase 13 project. Do not replace or renumber V1-V13.
This patch adds only V14 for Phase 14.

Main features:
- random app-generated Android installation identifier (not hardware fingerprinting)
- transactional active-device limit
- refresh-token revocation on device reset/sign-out
- user Account & devices UI
- support/admin device reset with audit reason
- configurable device policy
- admin support UI and API
- explicit lost-phone/reinstall/recovery/offline behavior

Default policy inserted by V14:
- max active devices: 2
- user sign-out-other-devices limit: 3
- reset window: 30 days

After applying:
1. Start backend and confirm Flyway applies V14 successfully.
2. Login from Android; a device record should be created.
3. Open Home -> Account & devices.
4. Verify same-installation re-login does not create a second device.
5. Test device-limit, sign-out-others, reset-limit and admin reset.
6. Verify GitHub Actions before moving on.

Important: V14 does not edit V12 or V13.
