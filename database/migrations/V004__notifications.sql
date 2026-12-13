-- V004: In-app notifications for Student and Admin accounts.
-- Additive/idempotent on top of V002/V003.
-- Run only on a backed-up, non-production CareerPath database.

SET XACT_ABORT ON;

BEGIN TRY
    BEGIN TRANSACTION;

    IF OBJECT_ID(N'dbo.notifications', N'U') IS NULL
    BEGIN
        CREATE TABLE dbo.notifications (
            id BIGINT IDENTITY(1,1) NOT NULL,
            account_id BIGINT NOT NULL,
            type VARCHAR(40) NOT NULL,
            title_vi NVARCHAR(300) NOT NULL,
            title_en NVARCHAR(300) NOT NULL,
            target_url NVARCHAR(300) NOT NULL,
            is_read BIT NOT NULL CONSTRAINT DF_notifications_is_read DEFAULT 0,
            created_at DATETIME2(0) NOT NULL CONSTRAINT DF_notifications_created_at DEFAULT SYSUTCDATETIME(),
            CONSTRAINT PK_notifications PRIMARY KEY (id),
            CONSTRAINT FK_notifications_account FOREIGN KEY (account_id)
                REFERENCES dbo.accounts(id) ON DELETE CASCADE
        );
    END;

    IF NOT EXISTS (
        SELECT 1 FROM sys.indexes
        WHERE name = N'IX_notifications_account_created'
          AND object_id = OBJECT_ID(N'dbo.notifications')
    )
    BEGIN
        CREATE INDEX IX_notifications_account_created
            ON dbo.notifications(account_id, is_read, created_at DESC, id DESC);
    END;

    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;

IF DATABASE_PRINCIPAL_ID(N'careerpath_app') IS NOT NULL
BEGIN
    GRANT SELECT, INSERT, UPDATE ON dbo.notifications TO [careerpath_app];
END;
