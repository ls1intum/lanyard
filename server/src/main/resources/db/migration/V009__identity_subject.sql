ALTER TABLE user_account
    ADD COLUMN oidc_issuer text,
    ADD COLUMN oidc_subject text,
    ADD CONSTRAINT user_account_oidc_identity_complete CHECK ((oidc_issuer IS NULL) = (oidc_subject IS NULL)),
    ADD CONSTRAINT user_account_oidc_identity_unique UNIQUE (oidc_issuer, oidc_subject);

UPDATE user_account SET last_platform_admin = false WHERE last_platform_admin;
