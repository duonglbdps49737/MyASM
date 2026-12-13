-- V006: One-time password reset tokens (SHA-256 hash stored, expires after 15 minutes).
-- Additive/idempotent on top of V005. Existing accounts and data are preserved.

SET XACT_ABORT ON;

BEGIN TRY
    BEGIN TRANSACTION;

    IF OBJECT_ID(N'dbo.password_reset_tokens', N'U') IS NULL
    BEGIN
        CREATE TABLE dbo.password_reset_tokens (
            id BIGINT IDENTITY(1,1) NOT NULL,
            account_id BIGINT NOT NULL,
            token_hash CHAR(64) NOT NULL,
            expires_at DATETIME2(0) NOT NULL,
            used_at DATETIME2(0) NULL,
            created_at DATETIME2(0) NOT NULL
                CONSTRAINT DF_password_reset_tokens_created_at DEFAULT SYSUTCDATETIME(),
            CONSTRAINT PK_password_reset_tokens PRIMARY KEY (id),
            CONSTRAINT UQ_password_reset_tokens_hash UNIQUE (token_hash),
            CONSTRAINT FK_password_reset_tokens_account FOREIGN KEY (account_id)
                REFERENCES dbo.accounts(id) ON DELETE CASCADE
        );
    END;

    IF NOT EXISTS (
        SELECT 1 FROM sys.indexes
        WHERE name = N'IX_password_reset_tokens_account_expires'
          AND object_id = OBJECT_ID(N'dbo.password_reset_tokens')
    )
    BEGIN
        CREATE INDEX IX_password_reset_tokens_account_expires
            ON dbo.password_reset_tokens(account_id, expires_at);
    END;

    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;

-- Least-privilege grants for password reset (UPDATE accounts.password_hash + token table lifecycle).
IF DATABASE_PRINCIPAL_ID(N'careerpath_app') IS NOT NULL
BEGIN
    GRANT UPDATE ON dbo.accounts TO [careerpath_app];
    GRANT SELECT, INSERT, UPDATE, DELETE ON dbo.password_reset_tokens TO [careerpath_app];
END;
