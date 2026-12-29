-- V012 - Auth password support: add password_hash column and modify constraints
-- to support both phone AND email (previously phone OR email only)

-- Add password_hash column for email+password authentication
ALTER TABLE identity_users ADD COLUMN password_hash text;

-- Remove the old constraint that required exactly one of phone or email
ALTER TABLE identity_users DROP CONSTRAINT IF EXISTS identity_users_phone_or_email_check;

-- Add new constraint: at least one of phone or email is required
ALTER TABLE identity_users ADD CONSTRAINT identity_users_phone_or_email_check 
  CHECK (phone IS NOT NULL OR email IS NOT NULL);

-- Add constraint: password_hash is required when email is present (email-based accounts)
ALTER TABLE identity_users ADD CONSTRAINT identity_users_password_check 
  CHECK (password_hash IS NOT NULL OR email IS NULL);

-- Add comment to document the new column
COMMENT ON COLUMN identity_users.password_hash IS 'BCrypt hash of the user password. Required for email-based authentication.';
