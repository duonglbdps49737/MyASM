-- V003: Admin account & role management permission and least-privilege grants.
-- Additive/idempotent on top of V002__careerpath_full_domain.sql.
-- Run only on a backed-up, non-production CareerPath database after V002.

SET XACT_ABORT ON;

BEGIN TRY
    BEGIN TRANSACTION;

    INSERT INTO dbo.permissions(code, name)
    SELECT seed.code, seed.name
    FROM (VALUES
        ('account.manage', N'Quản lý tài khoản và phân quyền')
    ) AS seed(code, name)
    WHERE NOT EXISTS (SELECT 1 FROM dbo.permissions existing WHERE existing.code = seed.code);

    INSERT INTO dbo.role_permissions(role_id, permission_id)
    SELECT r.id, p.id
    FROM dbo.roles r
    INNER JOIN dbo.permissions p ON p.code = 'account.manage'
    WHERE r.code = 'ADMIN'
      AND NOT EXISTS (
          SELECT 1 FROM dbo.role_permissions existing
          WHERE existing.role_id = r.id AND existing.permission_id = p.id
      );

    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;

IF DATABASE_PRINCIPAL_ID(N'careerpath_app') IS NOT NULL
BEGIN
    GRANT DELETE ON dbo.account_roles TO [careerpath_app];
END;
