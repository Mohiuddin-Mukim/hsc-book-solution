# Phase 13 Manual Payment Re-Purchase Fix

## Problem
The portal previously loaded the latest manual payment request and returned its raw status. An old `APPROVED` request therefore caused the portal to keep showing `Access Active` even after its subscription had expired.

## Correct rule
For a user + package:
1. An active subscription (`ends_at > now()`) wins and the portal returns `APPROVED` / `ACTIVE`.
2. Otherwise the latest `PENDING` request is shown as `PENDING`.
3. Otherwise the latest `REJECTED` request is shown as `REJECTED`.
4. Otherwise the portal returns `NEW`, allowing a fresh manual payment submission.
5. Expired `APPROVED` requests do not block a new purchase.
6. A newer rejected request cannot hide an older still-active entitlement.

No database migration is required for this fix. V12/V13 remain unchanged.
