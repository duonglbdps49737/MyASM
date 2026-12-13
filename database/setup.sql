IF OBJECT_ID(N'dbo.accounts', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.accounts (
        id BIGINT IDENTITY(1,1) NOT NULL,
        email NVARCHAR(254) NOT NULL,
        full_name NVARCHAR(100) NOT NULL,
        password_hash NVARCHAR(100) NOT NULL,
        created_at DATETIME2(0) NOT NULL
            CONSTRAINT DF_accounts_created_at DEFAULT SYSUTCDATETIME(),
        CONSTRAINT PK_accounts PRIMARY KEY (id),
        CONSTRAINT UQ_accounts_email UNIQUE (email)
    );
END;

IF SUSER_ID(N'careerpath_app') IS NOT NULL
   AND DATABASE_PRINCIPAL_ID(N'careerpath_app') IS NULL
BEGIN
    CREATE USER [careerpath_app] FOR LOGIN [careerpath_app];
END;

IF DATABASE_PRINCIPAL_ID(N'careerpath_app') IS NOT NULL
BEGIN
    GRANT SELECT, INSERT ON dbo.accounts TO [careerpath_app];
END;
