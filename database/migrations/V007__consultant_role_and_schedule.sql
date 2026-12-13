-- V007: Consultant role, permissions, account-to-consultant link, and schedule query index.
-- Additive/idempotent on top of V006. Existing accounts, consultants, and bookings are preserved.

SET XACT_ABORT ON;

BEGIN TRY
    BEGIN TRANSACTION;

    -- 1. Seed CONSULTANT role
    IF NOT EXISTS (SELECT 1 FROM dbo.roles WHERE code = 'CONSULTANT')
    BEGIN
        INSERT INTO dbo.roles(code, name)
        VALUES ('CONSULTANT', N'Chuyên viên tư vấn');
    END;

    -- 2. Seed consultant schedule permissions
    INSERT INTO dbo.permissions(code, name)
    SELECT seed.code, seed.name
    FROM (VALUES
        ('consultant.schedule.read', N'Xem lịch tư vấn được phân công'),
        ('consultant.schedule.update', N'Xác nhận hoặc từ chối lịch tư vấn được phân công')
    ) AS seed(code, name)
    WHERE NOT EXISTS (
        SELECT 1 FROM dbo.permissions existing WHERE existing.code = seed.code
    );

    -- 3. Map permissions to CONSULTANT and ADMIN roles
    INSERT INTO dbo.role_permissions(role_id, permission_id)
    SELECT r.id, p.id
    FROM (VALUES
        ('CONSULTANT', 'catalog.read'),
        ('CONSULTANT', 'consultant.schedule.read'),
        ('CONSULTANT', 'consultant.schedule.update'),
        ('ADMIN', 'consultant.schedule.read'),
        ('ADMIN', 'consultant.schedule.update')
    ) AS mapping(role_code, permission_code)
    INNER JOIN dbo.roles r ON r.code = mapping.role_code
    INNER JOIN dbo.permissions p ON p.code = mapping.permission_code
    WHERE NOT EXISTS (
        SELECT 1 FROM dbo.role_permissions existing
        WHERE existing.role_id = r.id AND existing.permission_id = p.id
    );

    -- 4. Link dbo.consultants to dbo.accounts (nullable 1-to-1)
    IF COL_LENGTH(N'dbo.consultants', N'account_id') IS NULL
    BEGIN
        ALTER TABLE dbo.consultants
            ADD account_id BIGINT NULL;
    END;

    IF NOT EXISTS (
        SELECT 1 FROM sys.foreign_keys
        WHERE name = N'FK_consultants_account'
          AND parent_object_id = OBJECT_ID(N'dbo.consultants')
    )
    BEGIN
        EXEC sp_executesql N'
            ALTER TABLE dbo.consultants
                ADD CONSTRAINT FK_consultants_account
                FOREIGN KEY (account_id) REFERENCES dbo.accounts(id) ON DELETE SET NULL;
        ';
    END;

    -- Filtered unique index allows multiple unlinked consultants (NULL) while enforcing 1-to-1 for linked accounts.
    IF NOT EXISTS (
        SELECT 1 FROM sys.indexes
        WHERE name = N'UX_consultants_account_id'
          AND object_id = OBJECT_ID(N'dbo.consultants')
    )
    BEGIN
        EXEC sp_executesql N'
            CREATE UNIQUE INDEX UX_consultants_account_id
                ON dbo.consultants(account_id)
                WHERE account_id IS NOT NULL;
        ';
    END;

    -- 5. Index for consultant schedule lookups by consultant and preferred_date
    IF NOT EXISTS (
        SELECT 1 FROM sys.indexes
        WHERE name = N'IX_booking_items_consultant_date'
          AND object_id = OBJECT_ID(N'dbo.booking_items')
    )
    BEGIN
        CREATE INDEX IX_booking_items_consultant_date
            ON dbo.booking_items(consultant_id, preferred_date);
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
    GRANT SELECT, INSERT, UPDATE ON dbo.consultants TO [careerpath_app];
    GRANT SELECT, INSERT, DELETE ON dbo.account_roles TO [careerpath_app];
    GRANT SELECT, INSERT, UPDATE ON dbo.bookings TO [careerpath_app];
    GRANT SELECT, INSERT ON dbo.booking_status_history TO [careerpath_app];
    GRANT SELECT, INSERT, UPDATE ON dbo.notifications TO [careerpath_app];
END;
