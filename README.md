# CareerPath Booking Portal

[![CI](https://github.com/duonglbdps49737/MyASM/actions/workflows/ci.yml/badge.svg)](https://github.com/duonglbdps49737/MyASM/actions/workflows/ci.yml)

Website Spring Boot MVC dùng Thymeleaf để sinh viên xem gói tư vấn học tập và nghề nghiệp, gom nhiều package vào giỏ, gửi một booking có lịch riêng cho từng package và theo dõi trạng thái; Admin xử lý booking đang chờ.

## Chạy project

- Cần Java 17.
- Cần SQL Server đang chạy, đã tạo database/tài khoản theo mục [Tài khoản và SQL Server](#tài-khoản-và-sql-server), và đã đặt các biến môi trường kết nối.
- Chạy bằng Maven Wrapper: `./mvnw spring-boot:run` (Windows: `mvnw.cmd spring-boot:run`).
- Mở `http://localhost:8080/home/index`.

Bootstrap được tải qua CDN, vì vậy giao diện Bootstrap cần kết nối Internet. CSS riêng của project nằm ở `src/main/resources/static/css/site.css`.

## Luồng xử lý chính

### Xem và tìm gói tư vấn

1. Trình duyệt gửi request đến `ConsultationController`.
2. Controller gọi `ConsultationCatalogService` để lấy dữ liệu song ngữ từ SQL Server và lọc theo từ khóa, loại hoặc khoảng giá.
3. Controller đặt dữ liệu vào `Model` rồi trả về tên template.
4. Thymeleaf đọc `Model` và render HTML.

### Gửi yêu cầu đặt lịch

1. `GET /booking/form` tạo `BookingForm` và gửi form cùng danh sách gói/chuyên viên sang Thymeleaf.
2. Form dùng `th:field` để binding dữ liệu. Các annotation Jakarta Validation kiểm tra nội dung ở server.
3. `POST /booking/save` nhận `@ModelAttribute`, kiểm tra `BindingResult`; nếu lỗi thì trả lại form để giữ dữ liệu và hiện lỗi.
4. Nếu hợp lệ, `BookingService` ghi booking, item và lịch sử `PENDING` vào SQL Server trong một transaction rồi chuyển hướng đến `/booking/list`.
5. Admin có role `ADMIN` xem `/admin/bookings` và chuyển booking đang `PENDING` sang `CONFIRMED` hoặc `REJECTED`; cập nhật trạng thái và lịch sử được ghi trong cùng transaction.

### Giỏ hàng và checkout

1. Tài khoản đã đăng nhập thêm package đang hoạt động vào `/cart`; mỗi package chỉ được thêm một lần.
2. Checkout nhập ngày, khung giờ và ghi chú cho từng package; server xác minh lại giỏ và đọc giá/tên/chuyên viên từ SQL Server.
3. Một lần checkout tạo một booking có nhiều `booking_items`; status/history áp dụng chung cho booking. Tạo booking, snapshot item, history ban đầu và chuyển giỏ sang `CONVERTED` cùng một transaction.

## Các URL Y1

| Chức năng | URL |
|---|---|
| Trang chủ | `/home/index` |
| Giới thiệu | `/home/about` |
| Trợ giúp | `/home/help` |
| Danh sách gói | `/consultation/list` |
| Tìm theo từ khóa | `/consultation/search?keyword=nghe` |
| Lọc theo loại | `/consultation/category/1` |
| Lọc theo giá | `/consultation/search-price?min=300000&max=450000` |
| Chi tiết gói | `/consultation/detail/1` |
| Form đặt lịch | `/booking/form?packageId=1` |
| Giỏ hàng | `/cart` |
| Checkout giỏ hàng | `/booking/checkout` |
| Lịch của tài khoản đang đăng nhập | `/booking/list` |
| Quản lý booking (Admin) | `/admin/bookings` |
| Đăng nhập | `/login` |
| Đăng ký | `/register` |
| Trạng thái ứng dụng | `/system/status` |

Có thể đổi ngôn ngữ bằng nút `VI / EN` trên thanh điều hướng. Mặc định là tiếng Việt; nội dung giao diện được đặt trong `messages.properties` và `messages_en.properties`.

## Tài khoản và SQL Server

Tài khoản đăng ký được lưu trong SQL Server. Nếu chưa có container, có thể tạo SQL Server 2025 cục bộ bằng Docker CLI (thay placeholder bằng mật khẩu mạnh; không đưa mật khẩu thật vào source code):

```bash
docker volume create careerpath-sql-data
docker run -d --name careerpath-sql-server \
  --hostname careerpath-sql-server \
  -e ACCEPT_EULA=Y \
  -e MSSQL_SA_PASSWORD='<your-strong-sa-password>' \
  -p 1433:1433 \
  -v careerpath-sql-data:/var/opt/mssql \
  mcr.microsoft.com/mssql/server:2025-latest
```

Trong DataGrip, tạo data source **Microsoft SQL Server** với host `localhost`, port `1433`, authentication **User & Password**, user `sa`, mật khẩu đã đặt cho container và database `master`. Nếu đã map container sang host port khác, dùng port đó. Với chứng chỉ local của container, có thể đặt JDBC property `trustServerCertificate=true`. DataGrip dùng để kết nối/chạy SQL; ứng dụng Spring Boot khởi chạy riêng bằng Maven và giao diện web mở trong trình duyệt.

Chạy lần lượt các bước sau trong DataGrip:

1. Mở `database/create-database.sql` từ data source `master` bằng user `sa`, rồi chạy toàn bộ file. Script tạo database `CareerPath` nếu chưa có.
2. Trong data source `master`, chạy riêng câu lệnh dưới đây để tạo login cho ứng dụng. Thay placeholder bằng mật khẩu mạnh và dùng đúng mật khẩu đó làm `DB_PASSWORD`; không commit mật khẩu thật.

   ```sql
   CREATE LOGIN [careerpath_app] WITH PASSWORD = '<your-strong-app-password>';
   ```

3. Chuyển database của data source sang `CareerPath`, mở `database/setup.sql` và chạy toàn bộ file. Script tạo bảng `dbo.accounts`, ánh xạ login `careerpath_app` thành database user và cấp quyền `SELECT`/`INSERT`.
4. Trên database kiểm thử đã backup, chạy lần lượt `database/migrations/V002__careerpath_full_domain.sql`, `V003__admin_account_management.sql`, `V004__notifications.sql` và `V005__cart_package_uniqueness.sql` trong database `CareerPath`. Các script bổ sung schema/quyền cho catalog, booking, Admin, thông báo và cart; V005 giữ nguyên dữ liệu và thêm unique index cho một giỏ ACTIVE/tài khoản cùng một package/giỏ.

SQL Server yêu cầu mật khẩu có ít nhất 8 ký tự và gồm ít nhất 3 trong 4 nhóm: chữ hoa, chữ thường, số và ký tự đặc biệt. Không dùng tài khoản `sa` cho ứng dụng.

Ứng dụng mặc định kết nối SQL Server tại `localhost:1433`. Cấu hình thông tin kết nối qua biến môi trường, không ghi mật khẩu vào source code:

```bash
export DB_URL='jdbc:sqlserver://localhost:1433;databaseName=CareerPath;encrypt=true;trustServerCertificate=true'
export DB_USERNAME='careerpath_app'
export DB_PASSWORD='your-careerpath-app-password'
./mvnw spring-boot:run
```

`DB_PASSWORD` là mật khẩu của login ứng dụng `careerpath_app`, không phải mật khẩu `sa`. Nếu Docker publish host port khác `1433`, cập nhật port trong `DB_URL`. `trustServerCertificate=true` dành cho môi trường local; khi triển khai, dùng chứng chỉ SQL Server hợp lệ và đặt `trustServerCertificate=false`. Khi chạy qua HTTPS, đặt thêm `SESSION_COOKIE_SECURE=true`.

Để cấp quyền Admin, đăng ký account bình thường sau khi đã áp dụng V002, sau đó mở `database/provision-admin.sql`, thay giá trị placeholder của `@AdminEmail` bằng email account và chạy trong database `CareerPath`. Không thêm role Admin qua form đăng ký công khai.

Nếu chạy ứng dụng từ IntelliJ IDEA, mở **Run > Edit Configurations**, chọn cấu hình Spring Boot của project và điền `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` trong **Environment variables**. Ví dụ, `DB_USERNAME` phải có giá trị thực `careerpath_app`; đừng nhập nguyên chuỗi `${DB_USERNAME}`. Sau đó lưu cấu hình và khởi động lại ứng dụng. Thông tin đăng nhập đã lưu trong DataGrip chỉ dùng cho kết nối DataGrip, không tự truyền sang tiến trình Spring Boot. Nếu chạy từ IDE khác, đặt ba biến này trong cấu hình chạy ứng dụng tương ứng.

Đăng ký bằng email và mật khẩu; mật khẩu được lưu dưới dạng BCrypt. Đăng nhập để đặt lịch; trang lịch chỉ hiển thị các yêu cầu mang email của tài khoản đang đăng nhập. Đăng xuất dùng POST và được bảo vệ bằng CSRF.

## Phạm vi dữ liệu

Account/RBAC, catalog, booking, notification và Cart/Checkout dùng SQL Server. Database CareerPath hiện đã áp dụng `setup.sql`, V002–V004; cần chạy V005 trước khi sử dụng luồng giỏ. Reports/export chưa triển khai và đang chờ chốt D-10. Dùng database kiểm thử riêng khi chạy migration.

## Kiểm thử tự động

### Yêu cầu

- Java 17 và Maven Wrapper (`./mvnw`).
- Chrome được cài trên máy chạy UI test. Selenium Manager tự tìm/tải ChromeDriver khi cần.
- Ứng dụng đã chạy tại `http://localhost:8080`; cấu hình SQL Server bằng `DB_URL`, `DB_USERNAME` và `DB_PASSWORD` như mục trên.
- Trong GitHub Actions, lưu `DB_PASSWORD` ở **Repository Settings → Secrets and variables → Actions → Secrets**; khai báo các biến môi trường trong workflow. Dùng database kiểm thử riêng.

### Lệnh chạy

Chạy test JUnit cho Controller/Service:

```bash
./mvnw test
```

Chạy Selenium/TestNG nhóm smoke trên máy cá nhân:

```bash
./mvnw -Pselenium verify -Dtestng.testnames=smoke -Dheadless=false
```

Chạy nhóm regression trên GitHub Actions/headless:

```bash
./mvnw -Pselenium verify -Dtestng.testnames=regression -Dheadless=true
```

Chạy cả smoke và regression:

```bash
./mvnw -Pselenium verify -Dheadless=true
```

`verify` chạy JUnit qua Surefire và UI test `*IT` qua Failsafe. TestNG suite và nhóm được cấu hình trong `src/test/resources/testng.xml`.

### Báo cáo

- JUnit/Surefire: `target/surefire-reports/`.
- Selenium/TestNG/Failsafe: `target/failsafe-reports/`.
- Ảnh chụp khi Selenium test lỗi: `target/failsafe-reports/screenshots/`.

Các thư mục này được tạo khi chạy test và bị `.gitignore` loại khỏi commit. File testcase Excel, tài liệu và thư mục minh chứng AI không bị ignore.

## CI badge

Workflow GitHub Actions nằm tại `.github/workflows/ci.yml`: tự động chạy nhóm `smoke` (JUnit + TestNG/Selenium headless) rồi đến toàn bộ test suite khi `push`/`pull_request` (và hỗ trợ chọn `smoke` / `regression` / `all` khi chạy thủ công qua `workflow_dispatch`), đồng thời tải báo cáo TestNG (`target/failsafe-reports/`) và Surefire (`target/surefire-reports/`) lên Artifacts.
