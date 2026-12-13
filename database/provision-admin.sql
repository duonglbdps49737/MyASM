-- Assign ADMIN to an account that has already been created through /register.
-- Replace the placeholder before executing; this script does not create credentials.
DECLARE @AdminEmail NVARCHAR(254) = N'<replace-with-registered-email>';
DECLARE @AccountId BIGINT;
DECLARE @AdminRoleId INT;

IF @AdminEmail = N'<replace-with-registered-email>'
    THROW 50001, 'Set @AdminEmail to the registered account that should receive ADMIN.', 1;

SET @AdminEmail = LOWER(LTRIM(RTRIM(@AdminEmail)));

SELECT @AccountId = id
FROM dbo.accounts
WHERE email = @AdminEmail;

IF @AccountId IS NULL
    THROW 50002, 'The account must be registered before ADMIN can be assigned.', 1;

SELECT @AdminRoleId = id
FROM dbo.roles
WHERE code = 'ADMIN';

IF @AdminRoleId IS NULL
    THROW 50003, 'Apply V002__careerpath_full_domain.sql before provisioning ADMIN.', 1;

IF NOT EXISTS (
    SELECT 1 FROM dbo.account_roles
    WHERE account_id = @AccountId AND role_id = @AdminRoleId
)
BEGIN
    INSERT INTO dbo.account_roles(account_id, role_id)
    VALUES (@AccountId, @AdminRoleId);
END;
