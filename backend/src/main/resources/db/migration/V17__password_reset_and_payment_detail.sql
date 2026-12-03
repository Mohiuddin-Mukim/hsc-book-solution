-- Gateway checkout deduplication requires persisting the provider checkout URL.
ALTER TABLE payment ADD COLUMN IF NOT EXISTS checkout_url TEXT;

-- Password reset OTP/session security and short-lived browser transaction-detail links.
CREATE TABLE IF NOT EXISTS password_reset_otp (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    email VARCHAR(320) NOT NULL,
    otp_hash CHAR(64) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    resend_available_at TIMESTAMPTZ NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    max_attempts INT NOT NULL DEFAULT 5,
    verified_at TIMESTAMPTZ,
    reset_token_hash CHAR(64),
    reset_token_expires_at TIMESTAMPTZ,
    reset_used_at TIMESTAMPTZ,
    used_at TIMESTAMPTZ,
    request_ip VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS ix_password_reset_email_created
    ON password_reset_otp(email, created_at DESC);
CREATE INDEX IF NOT EXISTS ix_password_reset_user_created
    ON password_reset_otp(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS ix_password_reset_token
    ON password_reset_otp(reset_token_hash);

CREATE TABLE IF NOT EXISTS payment_detail_session (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    token_hash CHAR(64) NOT NULL UNIQUE,
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    order_id UUID NOT NULL REFERENCES customer_order(id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS ix_payment_detail_session_expiry
    ON payment_detail_session(expires_at);
