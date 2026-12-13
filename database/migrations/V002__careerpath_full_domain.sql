-- V002: CareerPath relational domain foundation.
-- Additive/idempotent against the current V1 database created by database/setup.sql.
-- Run only after selecting a backed-up, non-production CareerPath database.
-- This migration is not wired to a migration runner and has not been applied.

SET XACT_ABORT ON;

BEGIN TRY
    BEGIN TRANSACTION;

    IF OBJECT_ID(N'dbo.roles', N'U') IS NULL
    BEGIN
        CREATE TABLE dbo.roles (
            id INT IDENTITY(1,1) NOT NULL,
            code VARCHAR(50) NOT NULL,
            name NVARCHAR(100) NOT NULL,
            CONSTRAINT PK_roles PRIMARY KEY (id),
            CONSTRAINT UQ_roles_code UNIQUE (code)
        );
    END;

    IF OBJECT_ID(N'dbo.permissions', N'U') IS NULL
    BEGIN
        CREATE TABLE dbo.permissions (
            id INT IDENTITY(1,1) NOT NULL,
            code VARCHAR(100) NOT NULL,
            name NVARCHAR(150) NOT NULL,
            CONSTRAINT PK_permissions PRIMARY KEY (id),
            CONSTRAINT UQ_permissions_code UNIQUE (code)
        );
    END;

    IF OBJECT_ID(N'dbo.account_roles', N'U') IS NULL
    BEGIN
        CREATE TABLE dbo.account_roles (
            account_id BIGINT NOT NULL,
            role_id INT NOT NULL,
            assigned_at DATETIME2(0) NOT NULL CONSTRAINT DF_account_roles_assigned_at DEFAULT SYSUTCDATETIME(),
            CONSTRAINT PK_account_roles PRIMARY KEY (account_id, role_id),
            CONSTRAINT FK_account_roles_accounts FOREIGN KEY (account_id) REFERENCES dbo.accounts(id),
            CONSTRAINT FK_account_roles_roles FOREIGN KEY (role_id) REFERENCES dbo.roles(id)
        );
    END;

    IF OBJECT_ID(N'dbo.role_permissions', N'U') IS NULL
    BEGIN
        CREATE TABLE dbo.role_permissions (
            role_id INT NOT NULL,
            permission_id INT NOT NULL,
            CONSTRAINT PK_role_permissions PRIMARY KEY (role_id, permission_id),
            CONSTRAINT FK_role_permissions_roles FOREIGN KEY (role_id) REFERENCES dbo.roles(id),
            CONSTRAINT FK_role_permissions_permissions FOREIGN KEY (permission_id) REFERENCES dbo.permissions(id)
        );
    END;

    IF OBJECT_ID(N'dbo.consultation_categories', N'U') IS NULL
    BEGIN
        CREATE TABLE dbo.consultation_categories (
            id INT IDENTITY(1,1) NOT NULL,
            code VARCHAR(50) NOT NULL,
            is_active BIT NOT NULL CONSTRAINT DF_consultation_categories_is_active DEFAULT 1,
            CONSTRAINT PK_consultation_categories PRIMARY KEY (id),
            CONSTRAINT UQ_consultation_categories_code UNIQUE (code)
        );
    END;

    IF OBJECT_ID(N'dbo.category_translations', N'U') IS NULL
    BEGIN
        CREATE TABLE dbo.category_translations (
            category_id INT NOT NULL,
            locale VARCHAR(10) NOT NULL,
            name NVARCHAR(150) NOT NULL,
            description NVARCHAR(1000) NULL,
            CONSTRAINT PK_category_translations PRIMARY KEY (category_id, locale),
            CONSTRAINT CK_category_translations_locale CHECK (locale IN ('vi', 'en')),
            CONSTRAINT FK_category_translations_category FOREIGN KEY (category_id)
                REFERENCES dbo.consultation_categories(id) ON DELETE CASCADE
        );
    END;

    IF OBJECT_ID(N'dbo.consultants', N'U') IS NULL
    BEGIN
        CREATE TABLE dbo.consultants (
            id INT IDENTITY(1,1) NOT NULL,
            code VARCHAR(50) NOT NULL,
            full_name NVARCHAR(100) NOT NULL,
            is_active BIT NOT NULL CONSTRAINT DF_consultants_is_active DEFAULT 1,
            created_at DATETIME2(0) NOT NULL CONSTRAINT DF_consultants_created_at DEFAULT SYSUTCDATETIME(),
            updated_at DATETIME2(0) NOT NULL CONSTRAINT DF_consultants_updated_at DEFAULT SYSUTCDATETIME(),
            CONSTRAINT PK_consultants PRIMARY KEY (id),
            CONSTRAINT UQ_consultants_code UNIQUE (code)
        );
    END;

    IF OBJECT_ID(N'dbo.consultant_translations', N'U') IS NULL
    BEGIN
        CREATE TABLE dbo.consultant_translations (
            consultant_id INT NOT NULL,
            locale VARCHAR(10) NOT NULL,
            specialty NVARCHAR(150) NOT NULL,
            introduction NVARCHAR(2000) NOT NULL,
            CONSTRAINT PK_consultant_translations PRIMARY KEY (consultant_id, locale),
            CONSTRAINT CK_consultant_translations_locale CHECK (locale IN ('vi', 'en')),
            CONSTRAINT FK_consultant_translations_consultant FOREIGN KEY (consultant_id)
                REFERENCES dbo.consultants(id) ON DELETE CASCADE
        );
    END;

    IF OBJECT_ID(N'dbo.consultation_packages', N'U') IS NULL
    BEGIN
        CREATE TABLE dbo.consultation_packages (
            id INT IDENTITY(1,1) NOT NULL,
            code VARCHAR(50) NOT NULL,
            category_id INT NOT NULL,
            consultant_id INT NOT NULL,
            price DECIMAL(12,2) NOT NULL,
            duration_minutes SMALLINT NOT NULL,
            image_url NVARCHAR(500) NOT NULL,
            is_active BIT NOT NULL CONSTRAINT DF_consultation_packages_is_active DEFAULT 1,
            is_featured BIT NOT NULL CONSTRAINT DF_consultation_packages_is_featured DEFAULT 0,
            created_at DATETIME2(0) NOT NULL CONSTRAINT DF_consultation_packages_created_at DEFAULT SYSUTCDATETIME(),
            updated_at DATETIME2(0) NOT NULL CONSTRAINT DF_consultation_packages_updated_at DEFAULT SYSUTCDATETIME(),
            CONSTRAINT PK_consultation_packages PRIMARY KEY (id),
            CONSTRAINT UQ_consultation_packages_code UNIQUE (code),
            CONSTRAINT CK_consultation_packages_price CHECK (price >= 0),
            CONSTRAINT CK_consultation_packages_duration CHECK (duration_minutes > 0),
            CONSTRAINT FK_consultation_packages_category FOREIGN KEY (category_id)
                REFERENCES dbo.consultation_categories(id),
            CONSTRAINT FK_consultation_packages_consultant FOREIGN KEY (consultant_id)
                REFERENCES dbo.consultants(id)
        );
    END;

    IF OBJECT_ID(N'dbo.package_translations', N'U') IS NULL
    BEGIN
        CREATE TABLE dbo.package_translations (
            package_id INT NOT NULL,
            locale VARCHAR(10) NOT NULL,
            name NVARCHAR(200) NOT NULL,
            description NVARCHAR(2000) NOT NULL,
            CONSTRAINT PK_package_translations PRIMARY KEY (package_id, locale),
            CONSTRAINT CK_package_translations_locale CHECK (locale IN ('vi', 'en')),
            CONSTRAINT FK_package_translations_package FOREIGN KEY (package_id)
                REFERENCES dbo.consultation_packages(id) ON DELETE CASCADE
        );
    END;

    IF OBJECT_ID(N'dbo.shopping_carts', N'U') IS NULL
    BEGIN
        CREATE TABLE dbo.shopping_carts (
            id BIGINT IDENTITY(1,1) NOT NULL,
            account_id BIGINT NOT NULL,
            status VARCHAR(20) NOT NULL CONSTRAINT DF_shopping_carts_status DEFAULT 'ACTIVE',
            created_at DATETIME2(0) NOT NULL CONSTRAINT DF_shopping_carts_created_at DEFAULT SYSUTCDATETIME(),
            updated_at DATETIME2(0) NOT NULL CONSTRAINT DF_shopping_carts_updated_at DEFAULT SYSUTCDATETIME(),
            CONSTRAINT PK_shopping_carts PRIMARY KEY (id),
            CONSTRAINT CK_shopping_carts_status CHECK (status IN ('ACTIVE', 'CONVERTED', 'ABANDONED')),
            CONSTRAINT FK_shopping_carts_account FOREIGN KEY (account_id) REFERENCES dbo.accounts(id)
        );
    END;

    IF OBJECT_ID(N'dbo.shopping_cart_items', N'U') IS NULL
    BEGIN
        CREATE TABLE dbo.shopping_cart_items (
            id BIGINT IDENTITY(1,1) NOT NULL,
            cart_id BIGINT NOT NULL,
            package_id INT NOT NULL,
            added_at DATETIME2(0) NOT NULL CONSTRAINT DF_shopping_cart_items_added_at DEFAULT SYSUTCDATETIME(),
            CONSTRAINT PK_shopping_cart_items PRIMARY KEY (id),
            CONSTRAINT FK_shopping_cart_items_cart FOREIGN KEY (cart_id)
                REFERENCES dbo.shopping_carts(id) ON DELETE CASCADE,
            CONSTRAINT FK_shopping_cart_items_package FOREIGN KEY (package_id)
                REFERENCES dbo.consultation_packages(id)
        );
    END;

    IF OBJECT_ID(N'dbo.bookings', N'U') IS NULL
    BEGIN
        CREATE TABLE dbo.bookings (
            id BIGINT IDENTITY(1,1) NOT NULL,
            account_id BIGINT NOT NULL,
            contact_name NVARCHAR(100) NOT NULL,
            contact_email NVARCHAR(254) NOT NULL,
            status VARCHAR(20) NOT NULL CONSTRAINT DF_bookings_status DEFAULT 'PENDING',
            created_at DATETIME2(0) NOT NULL CONSTRAINT DF_bookings_created_at DEFAULT SYSUTCDATETIME(),
            updated_at DATETIME2(0) NOT NULL CONSTRAINT DF_bookings_updated_at DEFAULT SYSUTCDATETIME(),
            CONSTRAINT PK_bookings PRIMARY KEY (id),
            CONSTRAINT CK_bookings_status CHECK (status IN ('PENDING', 'CONFIRMED', 'REJECTED')),
            CONSTRAINT FK_bookings_account FOREIGN KEY (account_id) REFERENCES dbo.accounts(id)
        );
    END;

    IF OBJECT_ID(N'dbo.booking_items', N'U') IS NULL
    BEGIN
        CREATE TABLE dbo.booking_items (
            id BIGINT IDENTITY(1,1) NOT NULL,
            booking_id BIGINT NOT NULL,
            package_id INT NULL,
            consultant_id INT NULL,
            package_name_snapshot NVARCHAR(200) NOT NULL,
            consultant_name_snapshot NVARCHAR(100) NOT NULL,
            price_snapshot DECIMAL(12,2) NOT NULL,
            duration_snapshot SMALLINT NOT NULL,
            preferred_date DATE NOT NULL,
            preferred_time NVARCHAR(50) NOT NULL,
            note NVARCHAR(255) NULL,
            CONSTRAINT PK_booking_items PRIMARY KEY (id),
            CONSTRAINT CK_booking_items_price CHECK (price_snapshot >= 0),
            CONSTRAINT CK_booking_items_duration CHECK (duration_snapshot > 0),
            CONSTRAINT FK_booking_items_booking FOREIGN KEY (booking_id) REFERENCES dbo.bookings(id),
            CONSTRAINT FK_booking_items_package FOREIGN KEY (package_id)
                REFERENCES dbo.consultation_packages(id) ON DELETE SET NULL,
            CONSTRAINT FK_booking_items_consultant FOREIGN KEY (consultant_id)
                REFERENCES dbo.consultants(id) ON DELETE SET NULL
        );
    END;

    IF OBJECT_ID(N'dbo.booking_status_history', N'U') IS NULL
    BEGIN
        CREATE TABLE dbo.booking_status_history (
            id BIGINT IDENTITY(1,1) NOT NULL,
            booking_id BIGINT NOT NULL,
            changed_by BIGINT NOT NULL,
            from_status VARCHAR(20) NULL,
            to_status VARCHAR(20) NOT NULL,
            changed_at DATETIME2(0) NOT NULL CONSTRAINT DF_booking_status_history_changed_at DEFAULT SYSUTCDATETIME(),
            note NVARCHAR(500) NULL,
            CONSTRAINT PK_booking_status_history PRIMARY KEY (id),
            CONSTRAINT CK_booking_status_history_to_status CHECK (to_status IN ('PENDING', 'CONFIRMED', 'REJECTED')),
            CONSTRAINT CK_booking_status_history_from_status CHECK (from_status IS NULL OR from_status IN ('PENDING', 'CONFIRMED', 'REJECTED')),
            CONSTRAINT FK_booking_status_history_booking FOREIGN KEY (booking_id) REFERENCES dbo.bookings(id),
            CONSTRAINT FK_booking_status_history_actor FOREIGN KEY (changed_by) REFERENCES dbo.accounts(id)
        );
    END;

    IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_consultation_packages_active_category' AND object_id = OBJECT_ID(N'dbo.consultation_packages'))
        CREATE INDEX IX_consultation_packages_active_category ON dbo.consultation_packages(is_active, category_id, price);
    IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_bookings_account_created' AND object_id = OBJECT_ID(N'dbo.bookings'))
        CREATE INDEX IX_bookings_account_created ON dbo.bookings(account_id, created_at DESC);
    IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_bookings_status_created' AND object_id = OBJECT_ID(N'dbo.bookings'))
        CREATE INDEX IX_bookings_status_created ON dbo.bookings(status, created_at DESC);
    IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_shopping_carts_account_status' AND object_id = OBJECT_ID(N'dbo.shopping_carts'))
        CREATE INDEX IX_shopping_carts_account_status ON dbo.shopping_carts(account_id, status);
    IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_booking_items_booking' AND object_id = OBJECT_ID(N'dbo.booking_items'))
        CREATE INDEX IX_booking_items_booking ON dbo.booking_items(booking_id);
    IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_booking_status_history_booking_changed' AND object_id = OBJECT_ID(N'dbo.booking_status_history'))
        CREATE INDEX IX_booking_status_history_booking_changed ON dbo.booking_status_history(booking_id, changed_at DESC);

    INSERT INTO dbo.roles(code, name)
    SELECT seed.code, seed.name
    FROM (VALUES ('STUDENT', N'Sinh viên'), ('ADMIN', N'Quản trị viên')) AS seed(code, name)
    WHERE NOT EXISTS (SELECT 1 FROM dbo.roles existing WHERE existing.code = seed.code);

    INSERT INTO dbo.permissions(code, name)
    SELECT seed.code, seed.name
    FROM (VALUES
        ('catalog.read', N'Xem danh mục'),
        ('catalog.manage', N'Quản lý danh mục'),
        ('booking.create', N'Tạo booking'),
        ('booking.read.own', N'Xem booking của mình'),
        ('booking.read.all', N'Xem tất cả booking'),
        ('booking.status.update', N'Cập nhật trạng thái booking'),
        ('cart.manage.own', N'Quản lý giỏ của mình'),
        ('report.read', N'Xem báo cáo')
    ) AS seed(code, name)
    WHERE NOT EXISTS (SELECT 1 FROM dbo.permissions existing WHERE existing.code = seed.code);

    INSERT INTO dbo.role_permissions(role_id, permission_id)
    SELECT r.id, p.id
    FROM (VALUES
        ('STUDENT', 'catalog.read'),
        ('STUDENT', 'booking.create'),
        ('STUDENT', 'booking.read.own'),
        ('STUDENT', 'cart.manage.own'),
        ('ADMIN', 'catalog.read'),
        ('ADMIN', 'catalog.manage'),
        ('ADMIN', 'booking.read.all'),
        ('ADMIN', 'booking.status.update'),
        ('ADMIN', 'report.read')
    ) AS seed(role_code, permission_code)
    INNER JOIN dbo.roles r ON r.code = seed.role_code
    INNER JOIN dbo.permissions p ON p.code = seed.permission_code
    WHERE NOT EXISTS (
        SELECT 1 FROM dbo.role_permissions existing
        WHERE existing.role_id = r.id AND existing.permission_id = p.id
    );

    INSERT INTO dbo.account_roles(account_id, role_id)
    SELECT a.id, r.id
    FROM dbo.accounts a
    CROSS JOIN dbo.roles r
    WHERE r.code = 'STUDENT'
      AND NOT EXISTS (SELECT 1 FROM dbo.account_roles assigned WHERE assigned.account_id = a.id);

    INSERT INTO dbo.consultation_categories(code, is_active)
    SELECT seed.code, 1
    FROM (VALUES ('career'), ('study'), ('skills')) AS seed(code)
    WHERE NOT EXISTS (SELECT 1 FROM dbo.consultation_categories existing WHERE existing.code = seed.code);

    INSERT INTO dbo.category_translations(category_id, locale, name, description)
    SELECT c.id, seed.locale, seed.name, seed.description
    FROM (VALUES
        ('career', 'vi', N'Định hướng nghề nghiệp', N'Khám phá hướng đi phù hợp với năng lực và mục tiêu của bạn.'),
        ('career', 'en', N'Career direction', NULL),
        ('study', 'vi', N'Kế hoạch học tập', N'Lập kế hoạch học tập rõ ràng cho từng giai đoạn.'),
        ('study', 'en', N'Study planning', NULL),
        ('skills', 'vi', N'Phát triển kỹ năng', N'Rèn luyện kỹ năng học tập và chuẩn bị cho công việc.'),
        ('skills', 'en', N'Skill development', NULL)
    ) AS seed(category_code, locale, name, description)
    INNER JOIN dbo.consultation_categories c ON c.code = seed.category_code
    WHERE NOT EXISTS (
        SELECT 1 FROM dbo.category_translations existing
        WHERE existing.category_id = c.id AND existing.locale = seed.locale
    );

    INSERT INTO dbo.consultants(code, full_name, is_active)
    SELECT seed.code, seed.full_name, 1
    FROM (VALUES
        ('consultant-01', N'Nguyễn Minh Anh'),
        ('consultant-02', N'Trần Quốc Bảo'),
        ('consultant-03', N'Lê Thu Hà')
    ) AS seed(code, full_name)
    WHERE NOT EXISTS (SELECT 1 FROM dbo.consultants existing WHERE existing.code = seed.code);

    INSERT INTO dbo.consultant_translations(consultant_id, locale, specialty, introduction)
    SELECT c.id, seed.locale, seed.specialty, seed.introduction
    FROM (VALUES
        ('consultant-01', 'vi', N'Tư vấn nghề nghiệp', N'Đồng hành cùng sinh viên khám phá điểm mạnh và chọn hướng đi phù hợp.'),
        ('consultant-01', 'en', N'Career guidance', N'Helps students recognize their strengths and choose a direction that fits.'),
        ('consultant-02', 'vi', N'Kế hoạch học tập', N'Giúp sinh viên xây dựng lộ trình học tập thực tế, cân bằng và dễ theo dõi.'),
        ('consultant-02', 'en', N'Study planning', N'Helps students build a practical, balanced study plan they can follow.'),
        ('consultant-03', 'vi', N'Kỹ năng phát triển bản thân', N'Tập trung vào kỹ năng giao tiếp, phỏng vấn và chuẩn bị đi làm.'),
        ('consultant-03', 'en', N'Personal development skills', N'Focuses on communication, interview practice, and workplace readiness.')
    ) AS seed(consultant_code, locale, specialty, introduction)
    INNER JOIN dbo.consultants c ON c.code = seed.consultant_code
    WHERE NOT EXISTS (
        SELECT 1 FROM dbo.consultant_translations existing
        WHERE existing.consultant_id = c.id AND existing.locale = seed.locale
    );

    INSERT INTO dbo.consultation_packages(code, category_id, consultant_id, price, duration_minutes, image_url, is_active, is_featured)
    SELECT seed.code, category.id, consultant.id, seed.price, seed.duration_minutes, seed.image_url, 1, seed.is_featured
    FROM (VALUES
        ('package-01', 'career', 'consultant-01', CAST(450000 AS DECIMAL(12,2)), CAST(60 AS SMALLINT), N'/images/career.svg', CAST(1 AS BIT)),
        ('package-02', 'study', 'consultant-02', CAST(350000 AS DECIMAL(12,2)), CAST(45 AS SMALLINT), N'/images/study.svg', CAST(1 AS BIT)),
        ('package-03', 'career', 'consultant-01', CAST(400000 AS DECIMAL(12,2)), CAST(50 AS SMALLINT), N'/images/career.svg', CAST(1 AS BIT)),
        ('package-04', 'skills', 'consultant-03', CAST(500000 AS DECIMAL(12,2)), CAST(60 AS SMALLINT), N'/images/skills.svg', CAST(1 AS BIT)),
        ('package-05', 'study', 'consultant-02', CAST(300000 AS DECIMAL(12,2)), CAST(45 AS SMALLINT), N'/images/study.svg', CAST(0 AS BIT)),
        ('package-06', 'skills', 'consultant-03', CAST(380000 AS DECIMAL(12,2)), CAST(50 AS SMALLINT), N'/images/skills.svg', CAST(0 AS BIT))
    ) AS seed(code, category_code, consultant_code, price, duration_minutes, image_url, is_featured)
    INNER JOIN dbo.consultation_categories category ON category.code = seed.category_code
    INNER JOIN dbo.consultants consultant ON consultant.code = seed.consultant_code
    WHERE NOT EXISTS (SELECT 1 FROM dbo.consultation_packages existing WHERE existing.code = seed.code);

    INSERT INTO dbo.package_translations(package_id, locale, name, description)
    SELECT p.id, seed.locale, seed.name, seed.description
    FROM (VALUES
        ('package-01', 'vi', N'Khám phá thế mạnh nghề nghiệp', N'Trao đổi 1:1 để nhận diện thế mạnh, sở thích và những nhóm nghề phù hợp với bạn.'),
        ('package-01', 'en', N'Discover your career strengths', N'A one-to-one conversation to identify your strengths, interests, and career paths that may suit you.'),
        ('package-02', 'vi', N'Lập kế hoạch học kỳ hiệu quả', N'Cùng chuyên viên xây dựng kế hoạch học tập theo môn học, mục tiêu và thời gian biểu.'),
        ('package-02', 'en', N'Plan a successful semester', N'Work with a consultant to plan your courses, goals, and weekly schedule.'),
        ('package-03', 'vi', N'Chọn chuyên ngành phù hợp', N'So sánh các lựa chọn chuyên ngành dựa trên năng lực, sở thích và cơ hội nghề nghiệp.'),
        ('package-03', 'en', N'Choose the right major', N'Compare majors based on your strengths, interests, and career opportunities.'),
        ('package-04', 'vi', N'Chuẩn bị CV và phỏng vấn', N'Rà soát CV và luyện tập cách trả lời các câu hỏi phỏng vấn thường gặp.'),
        ('package-04', 'en', N'Prepare your CV and interview', N'Review your CV and practice answers to common interview questions.'),
        ('package-05', 'vi', N'Xây dựng thói quen học tập', N'Tìm phương pháp học phù hợp và lên kế hoạch duy trì thói quen mỗi tuần.'),
        ('package-05', 'en', N'Build better study habits', N'Find study methods that work for you and plan how to keep the habit each week.'),
        ('package-06', 'vi', N'Kỹ năng giao tiếp nơi làm việc', N'Thực hành giao tiếp chuyên nghiệp, làm việc nhóm và phản hồi trong môi trường công việc.'),
        ('package-06', 'en', N'Workplace communication skills', N'Practice professional communication, teamwork, and giving feedback at work.')
    ) AS seed(package_code, locale, name, description)
    INNER JOIN dbo.consultation_packages p ON p.code = seed.package_code
    WHERE NOT EXISTS (
        SELECT 1 FROM dbo.package_translations existing
        WHERE existing.package_id = p.id AND existing.locale = seed.locale
    );

    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;

-- Extend the application's least-privilege grants only when its DB principal exists.
IF DATABASE_PRINCIPAL_ID(N'careerpath_app') IS NOT NULL
BEGIN
    GRANT SELECT ON dbo.roles TO [careerpath_app];
    GRANT SELECT ON dbo.permissions TO [careerpath_app];
    GRANT SELECT ON dbo.role_permissions TO [careerpath_app];
    GRANT SELECT, INSERT ON dbo.account_roles TO [careerpath_app];
    GRANT SELECT, INSERT, UPDATE ON dbo.consultation_categories TO [careerpath_app];
    GRANT SELECT, INSERT, UPDATE ON dbo.category_translations TO [careerpath_app];
    GRANT SELECT, INSERT, UPDATE ON dbo.consultants TO [careerpath_app];
    GRANT SELECT, INSERT, UPDATE ON dbo.consultant_translations TO [careerpath_app];
    GRANT SELECT, INSERT, UPDATE ON dbo.consultation_packages TO [careerpath_app];
    GRANT SELECT, INSERT, UPDATE ON dbo.package_translations TO [careerpath_app];
    GRANT SELECT, INSERT, UPDATE, DELETE ON dbo.shopping_carts TO [careerpath_app];
    GRANT SELECT, INSERT, UPDATE, DELETE ON dbo.shopping_cart_items TO [careerpath_app];
    GRANT SELECT, INSERT, UPDATE ON dbo.bookings TO [careerpath_app];
    GRANT SELECT, INSERT ON dbo.booking_items TO [careerpath_app];
    GRANT SELECT, INSERT ON dbo.booking_status_history TO [careerpath_app];
END;
