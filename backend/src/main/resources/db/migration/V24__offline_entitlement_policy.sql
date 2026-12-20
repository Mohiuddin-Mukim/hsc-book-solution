-- Distinguish paid offline packages from free/unpriced content. Existing manifests
-- remain protected by the conservative default until refreshed from the new API.
ALTER TABLE offline_manifest
    ADD COLUMN IF NOT EXISTS entitlement_required BOOLEAN NOT NULL DEFAULT TRUE;
