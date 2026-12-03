Phase 16 - Password Reset Security Fix

Apply this patch on top of the already-applied Phase 16 PasswordReset + PaymentDedup + TransactionSync patch.

Purpose:
- OTP destination is always the registered email stored in app_user.
- Android sends the email only once as the account identifier for request-otp.
- After OTP request, verify-otp uses challengeId + OTP; the email is not sent again.
- Successful password reset uses the existing application PasswordEncoder.
- No new migration is required.

Important:
Do NOT replace the whole project with this ZIP. Copy these modified files into the current project, then run the backend migration check and Android build/tests.
