-- V008: Composite index for consultant time-slot conflict lookups on dbo.booking_items.
-- Additive/idempotent on top of V007. Existing rows and earlier migrations are preserved.

SET XACT_ABORT ON;

BEGIN TRY
    BEGIN TRANSACTION;

    IF NOT EXISTS (
        SELECT 1 FROM sys.indexes
        WHERE name = N'IX_booking_items_consultant_date_time'
          AND object_id = OBJECT_ID(N'dbo.booking_items')
    )
    BEGIN
        CREATE INDEX IX_booking_items_consultant_date_time
            ON dbo.booking_items(consultant_id, preferred_date, preferred_time);
    END;

    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;

-- Least-privilege grants for careerpath_app (idempotent).
IF DATABASE_PRINCIPAL_ID(N'careerpath_app') IS NOT NULL
BEGIN
    GRANT SELECT, INSERT, UPDATE ON dbo.booking_items TO [careerpath_app];
    GRANT SELECT, UPDATE ON dbo.consultants TO [careerpath_app];
END;
