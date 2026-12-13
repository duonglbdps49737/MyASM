# Spec: CareerPath Website Administration (`/admin/**`)

> **Trạng thái:** Implemented (đã hoàn tất code & 52 unit/MockMvc tests ngày 2026-12-11 — chờ xác minh runtime với SQL Server kiểm thử)  
> **Phạm vi liên quan:** `docs/database-foundation/`, `tasks/plan.md`, `database/migrations/`

---

## 1. Objective

Hoàn thiện phân hệ **Quản trị website (`/admin/**`)** của CareerPath Booking Portal để quản trị viên (`ADMIN`) có thể vận hành toàn bộ dữ liệu lõi trên SQL Server thay cho dữ liệu mẫu in-memory:

1. **Quản lý Booking (`/admin/bookings`):** Lọc danh sách theo trạng thái, xem số lượng chờ xử lý (`pendingCount`), xem chi tiết booking kèm lịch sử thay đổi trạng thái (`booking_status_history`), và xác nhận/từ chối (`CONFIRMED` / `REJECTED`) kèm ghi chú lý do (`note`) một cách nguyên tử.
2. **Chuyển Catalog sang SQL Server & Admin Catalog CRUD (`/admin/catalog/**`):** Chuyển danh mục (`consultation_categories`), chuyên viên (`consultants`), gói tư vấn (`consultation_packages`) và bản dịch VI/EN (`*_translations`) từ `ConsultationCatalogService` in-memory sang SQL Server; xây dựng giao diện Admin thêm, sửa, ẩn/mở lại (`is_active`) với nội dung song ngữ VI/EN đầy đủ.
3. **Quản lý Tài khoản & Phân quyền (`/admin/accounts`):** Xem danh sách tài khoản cùng role hiện tại, cấp/thu hồi role (`STUDENT`, `ADMIN`) an toàn (có migration bổ sung `V003` cho permission `account.manage` và quyền `DELETE` trên `dbo.account_roles`), chặn tự gỡ `ADMIN` của chính mình và chặn trạng thái tài khoản không có role.

**Ngoài phạm vi Spec này:** Giỏ đặt lịch & checkout (Phase 5 — chờ D-01…D-03), Báo cáo & export (Phase 6 — chờ D-10), thanh toán/hoàn tiền, lịch rảnh chuyên viên, upload file ảnh nhị phân.

---

## 2. Tech Stack

- **Ngôn ngữ & Runtime:** Java 17
- **Framework:** Spring Boot `4.2.0` (`spring-boot-starter-webmvc`, `spring-boot-starter-thymeleaf`, `spring-boot-starter-validation`, `spring-boot-starter-jdbc`, `spring-boot-starter-security`)
- **CSDL & Driver:** Microsoft SQL Server, `com.microsoft.sqlserver:mssql-jdbc:13.6.2.jre11` (truy cập qua `JdbcTemplate`, transaction qua `@Transactional`)
- **Frontend:** Thymeleaf SSR + Bootstrap `5.3.9` (CDN) + `src/main/resources/static/css/site.css`
- **Kiểm thử:** JUnit 5, Spring Boot Test (`@WebMvcTest`, MockMvc, Mockito, `spring-security-test`), TestNG `7.12.0` + Selenium (`-Pselenium`)

---

## 3. Commands

```bash
# Biên dịch kiểm tra nhanh (không chạy test)
./mvnw -DskipTests compile

# Biên dịch offline khi môi trường không có mạng (theo HANDOFF.md)
mvn -q -o org.apache.maven.plugins:maven-resources-plugin:3.3.1:resources org.apache.maven.plugins:maven-compiler-plugin:3.13.0:compile

# Chạy toàn bộ unit & controller tests (JUnit / Surefire)
./mvnw test

# Chạy ứng dụng local (cần DB_URL, DB_USERNAME, DB_PASSWORD)
./mvnw spring-boot:run

# Chạy UI E2E tests (yêu cầu app đang chạy ở http://localhost:8080 và có Chrome)
./mvnw -Pselenium verify -Dtestng.testnames=smoke -Dheadless=true
./mvnw -Pselenium verify -Dtestng.testnames=regression -Dheadless=true
```

---

## 4. Project Structure

```text
database/
  create-database.sql                      # Tạo DB CareerPath
  setup.sql                                # Tạo dbo.accounts + user careerpath_app
  provision-admin.sql                      # Cấp role ADMIN qua SQL cho account đầu tiên
  migrations/
    V002__careerpath_full_domain.sql       # Schema RBAC, Catalog VI/EN, Cart, Booking, History
    V003__admin_account_management.sql     # (Mới - theo Spec) Permission account.manage & GRANT DELETE account_roles
docs/
  database-foundation/                     # Tài liệu nền CSDL, ERD, scope, open-decisions
  specs/
    admin-portal-spec.md                   # Spec này
src/main/java/poly/asmjav203/
  config/                                  # SecurityConfig, WebConfig, CurrentUserModelAdvice
  controller/                              # Home, Consultation, Booking, Auth, Admin* controllers
  model/                                   # Form DTOs, domain models, enums
  service/                                 # AccountService, BookingService, Catalog*, Admin* services
src/main/resources/
  application.properties                   # Cấu hình datasource, i18n, session cookie, error masking
  messages.properties                      # Nhãn UI tiếng Việt (mặc định)
  messages_en.properties                   # Nhãn UI tiếng Anh
  static/css/site.css                      # Stylesheet toàn site + admin components
  static/images/                           # SVG minh họa (/images/career.svg, study.svg, skills.svg)
  templates/
    fragments/layout.html                  # Header, sidebar (menu Admin), footer
    admin/                                 # Giao diện quản trị (bookings, catalog, accounts)
src/test/java/poly/asmjav203/
  controller/                              # @WebMvcTest + MockMvc + Security tests
  service/                                 # Unit tests với mocked JdbcTemplate
  ui/                                      # TestNG + Selenium Page Objects & IT tests
tasks/
  plan.md                                  # Kế hoạch triển khai theo phase
  todo.md                                  # Checklist task & verification
```

---

## 5. Code Style

- **Controller & Service:** Constructor injection; không dùng field `@Autowired`; đặt validate bean bằng Jakarta Validation (`@Valid`, `BindingResult`) và kiểm tra nghiệp vụ ở server.
- **SQL & Transaction:** Viết parameterized SQL rõ ràng với `JdbcTemplate`; mọi thao tác ghi nhiều bảng dùng `@Transactional`; không nối chuỗi dữ liệu đầu vào vào SQL.
- **Templates & CSS:** Dùng Thymeleaf `th:text`, `th:action` (tự sinh CSRF token), `fragments/layout`; tuân thủ CSP trong `SecurityConfig` (`default-src 'self'`, **không** viết inline `<script>` hay inline `style`).
- **i18n:** Mọi nhãn UI tĩnh đặt trong cả `messages.properties` và `messages_en.properties`.

**Ví dụ chuẩn phong cách trong dự án (`AdminBookingController` & `BookingService`):**

```java
@PostMapping("/{id}/status")
public String updateStatus(
        @PathVariable long id,
        @RequestParam BookingStatus status,
        @RequestParam(required = false) String note,
        Principal principal,
        RedirectAttributes redirectAttributes) {
    boolean updated = bookingService.updateStatus(id, status, note, principal.getName());
    redirectAttributes.addFlashAttribute(
            updated ? "bookingStatusUpdated" : "bookingStatusStale",
            true);
    return "redirect:/admin/bookings";
}
```

```java
@Transactional
public boolean updateStatus(long bookingId, BookingStatus targetStatus, String note, String adminEmail) {
    if (targetStatus == null || targetStatus == BookingStatus.PENDING) {
        return false;
    }
    int updated = jdbcTemplate.update(
            "UPDATE dbo.bookings SET status = ?, updated_at = SYSUTCDATETIME() "
                    + "WHERE id = ? AND status = 'PENDING'",
            targetStatus.name(), bookingId);
    if (updated != 1) {
        return false;
    }
    // Ghi log append-only vào dbo.booking_status_history trong cùng transaction
    return true;
}
```

---

## 6. Thiết kế chi tiết 3 phân hệ Quản trị

### 6.1. Hoàn thiện Quản lý Booking (`/admin/bookings`)

- **Danh sách & Lọc (`GET /admin/bookings`):**
  - Hỗ trợ query param tùy chọn `?status=PENDING|CONFIRMED|REJECTED` (mặc định hiển thị tất cả).
  - Hiển thị badge/bộ đếm `pendingCount` trực tiếp trên giao diện.
  - Mỗi dòng hiển thị mã booking, sinh viên, gói, chuyên viên, ngày/giờ, ghi chú của sinh viên, trạng thái hiện tại, nút xem chi tiết và thao tác nhanh (khi `PENDING`).
- **Chi tiết & Lịch sử trạng thái (`GET /admin/bookings/{id}`):**
  - Hiển thị đầy đủ thông tin booking + item snapshot (`package_name_snapshot`, `consultant_name_snapshot`, `price_snapshot`, `duration_snapshot`, `preferred_date`, `preferred_time`, `note`).
  - Hiển thị bảng lịch sử thay đổi trạng thái từ `dbo.booking_status_history` (`from_status`, `to_status`, email/tên người thực hiện `changed_by`, `changed_at`, `note`).
  - Trả về `404` nếu `bookingId` không tồn tại.
- **Xác nhận / Từ chối kèm ghi chú (`POST /admin/bookings/{id}/status`):**
  - Nhận `status` (`CONFIRMED` hoặc `REJECTED`) và `note` (tùy chọn, tối đa 500 ký tự theo cột `NVARCHAR(500)` của `booking_status_history`, trim khoảng trắng; chuỗi rỗng lưu `NULL`; quá 500 ký tự báo lỗi validation/flash error và không đổi trạng thái).
  - Chỉ đổi khi booking đang `PENDING`; ghi nhận `changed_by`, `from_status = 'PENDING'`, `to_status`, `note` vào `dbo.booking_status_history` trong cùng transaction.

### 6.2. Catalog Persistence & Admin Catalog CRUD (`/admin/catalog/**`)

- **Chuyển Catalog sang SQL Server (Phase 2):**
  - Đọc `consultation_categories`, `consultants`, `consultation_packages` từ DB kèm bản dịch theo `LocaleContextHolder.getLocale().getLanguage()` (`en` nếu `en`, mặc định `vi`, fallback về `vi` nếu thiếu).
  - Bảng `consultation_packages` tính `bookingCount` động theo số booking không bị từ chối (`b.status IN ('PENDING', 'CONFIRMED')`, D-09 đã chốt).
  - Giao diện công khai (`/home/index`, `/consultation/**`, `/booking/form`, `/booking/save`) tiếp tục hoạt động với chỉ các mục `is_active = 1` (và gói có category + consultant đều đang `is_active = 1` hoặc kiểm tra chặt khi đặt lịch).
  - `BookingService.create(...)` dùng tên gói theo locale hiện tại từ DB catalog (không phụ thuộc message key `catalog.package.{id}.name`).
- **Admin Catalog Management (`/admin/catalog/**`):**
  - **Gói tư vấn (`/admin/catalog/packages`):** Danh sách gồm cả gói `active` và `inactive`; form tạo mới & chỉnh sửa: `code` (unique, `^[a-z0-9-]+$`), `categoryId`, `consultantId`, `price` (>= 0), `durationMinutes` (> 0), `imageUrl` (chọn từ `/images/career.svg`, `/images/study.svg`, `/images/skills.svg` hoặc nhập đường dẫn nội bộ `/images/...` hợp lệ), `active`, `featured`, cùng 2 cặp trường bắt buộc song ngữ **VI** (`nameVi`, `descriptionVi`) và **EN** (`nameEn`, `descriptionEn`). Nút bật/tắt `is_active` (POST + CSRF) thay cho xóa cứng.
  - **Chuyên viên (`/admin/catalog/consultants`):** Danh sách tất cả chuyên viên; tạo mới & chỉnh sửa: `code`, `fullName`, `active`, song ngữ VI/EN (`specialtyVi/En`, `introductionVi/En`); nút bật/tắt `is_active`.
  - **Danh mục (`/admin/catalog/categories`):** Danh sách tất cả danh mục; tạo mới & chỉnh sửa: `code`, `active`, song ngữ VI/EN (`nameVi/En`, `descriptionVi/En`); nút bật/tắt `is_active`.
  - **Toàn vẹn:** Không xóa cứng category/consultant/package; lưu bảng chính + 2 dòng `vi`/`en` trong bảng `*_translations` trong cùng `@Transactional`. Xử lý trùng `code` (`DuplicateKeyException`) thành field error rõ ràng.

### 6.3. Quản lý Tài khoản & Phân quyền (`/admin/accounts`)

- **Migration bổ sung `database/migrations/V003__admin_account_management.sql` (additive, idempotent):**
  - Thêm permission `account.manage` (`Quản lý tài khoản và phân quyền`) và gán cho role `ADMIN` trong `dbo.role_permissions`.
  - Cấp thêm `GRANT DELETE ON dbo.account_roles TO [careerpath_app];` (chỉ khi principal `careerpath_app` tồn tại).
- **Chức năng UI (`/admin/accounts`):**
  - Danh sách tài khoản (`id`, `email`, `full_name`, `created_at`, các role đang có), hỗ trợ tìm kiếm theo email/tên.
  - Cập nhật role (`STUDENT`, `ADMIN`) cho tài khoản qua `POST /admin/accounts/{id}/roles`:
    - **Chặn tự gỡ quyền:** Admin đang đăng nhập không được bỏ role `ADMIN` của chính tài khoản mình.
    - **Bảo toàn tối thiểu 1 role:** Mỗi tài khoản phải giữ ít nhất 1 role (không cho lưu danh sách role rỗng).
    - **Bảo toàn Admin cuối cùng:** Không được gỡ role `ADMIN` nếu đó là tài khoản `ADMIN` duy nhất còn lại trong hệ thống.
    - Ghi nhận thay đổi trong `@Transactional`; hiển thị flash message thành công/lỗi rõ ràng.
- **Điều hướng Admin:** Cập nhật menu sidebar/header/dropdown trong `fragments/layout.html` để Admin truy cập nhanh 3 mục: **Quản lý booking** (`/admin/bookings`), **Quản lý danh mục** (`/admin/catalog/packages`), **Quản lý tài khoản** (`/admin/accounts`).

---

## 7. Testing Strategy

- **Unit Tests (`*ServiceTest`, JUnit 5 + Mockito):**
  - Cập nhật `AccountServiceTest` để mock đầy đủ luồng gán role `STUDENT` khi đăng ký và kiểm tra `loadUserByUsername`.
  - `BookingServiceTest`: test `create`, `findAll(statusFilter)`, `findDetailById`, `findStatusHistory`, `updateStatus` với `note` (hợp lệ, rỗng, quá 500 ký tự, stale không phải `PENDING`, `PENDING` không hợp lệ).
  - `AdminCatalogServiceTest` & `ConsultationCatalogServiceTest`: test query song ngữ VI/EN, `bookingCount` chỉ đếm `PENDING + CONFIRMED`, validation trùng `code`, lưu transaction `*_translations`, toggle `is_active`.
  - `AdminAccountServiceTest`: test cấp/thu hồi role, chặn tự gỡ `ADMIN` của chính mình, chặn xóa role cuối cùng, chặn gỡ `ADMIN` cuối cùng.
- **Controller / Security Tests (`*ControllerTest`, `@WebMvcTest` + `@Import(SecurityConfig.class)` + MockMvc):**
  - Xác minh mọi `GET`/`POST` dưới `/admin/**`: Anonymous -> redirect `/login`; `ROLE_STUDENT` -> `403 Forbidden`; `ROLE_ADMIN` -> `200`/`302`; POST thiếu CSRF -> `403 Forbidden`.
  - Xác minh binding/validation lỗi form Catalog CRUD (thiếu VI/EN, giá âm, `imageUrl` không hợp lệ `/images/...`, trùng `code`), note > 500 ký tự ở `/admin/bookings/{id}/status`, lỗi tự gỡ role ở `/admin/accounts`.
- **UI E2E (TestNG + Selenium):** Cập nhật/bổ sung smoke test sau khi chạy DB kiểm thử.

---

## 8. Boundaries

- **Always do:**
  - Validate toàn bộ dữ liệu đầu vào ở server (Jakarta Validation + kiểm tra nghiệp vụ).
  - Dùng parameterized SQL với `JdbcTemplate`; bọc các thao tác ghi đa bảng trong `@Transactional`.
  - Bảo vệ mọi route `/admin/**` bằng `ROLE_ADMIN` và CSRF trên tất cả form `POST`.
  - Cập nhật đầy đủ cả `messages.properties` (VI) và `messages_en.properties` (EN).
  - Chạy `./mvnw test` và kiểm tra mọi test đều pass sau mỗi lát cắt triển khai; cập nhật `tasks/todo.md`.
- **Ask first:**
  - Chạy DDL (`V002`, `V003`, `provision-admin.sql`) lên bất kỳ SQL Server database nào.
  - Thay đổi cấu hình CSP trong `SecurityConfig`, thêm dependency mới vào `pom.xml`, hoặc chỉnh sửa `.github/workflows/`.
  - Mở rộng phạm vi sang Cart/Checkout (Phase 5) hoặc Reports (Phase 6).
- **Never do:**
  - Commit mật khẩu DB, secret, hoặc tạo tài khoản Admin mặc định hard-code trong repo.
  - Dùng `DROP`/`TRUNCATE` hay hard-delete dữ liệu catalog đang có booking tham chiếu.
  - Cho phép đăng ký công khai gán role `ADMIN`, hoặc cho phép Admin tự gỡ role `ADMIN` của chính mình.
  - Bỏ qua / xóa / làm yếu assertion của test đang fail mà không có sự đồng ý.
  - Viết inline JS/CSS vi phạm Content Security Policy.

---

## 9. Success Criteria

Spec được xem là hoàn thành khi đạt đủ các tiêu chí kiểm chứng sau:

1. **Booking Admin:**
   - Admin lọc được `/admin/bookings` theo `ALL / PENDING / CONFIRMED / REJECTED`, thấy đúng `pendingCount`.
   - `/admin/bookings/{id}` hiển thị chi tiết booking + toàn bộ lịch sử từ `booking_status_history`; ID không tồn tại trả `404`.
   - Admin đổi trạng thái `PENDING → CONFIRMED` hoặc `REJECTED` kèm `note` (≤ 500 ký tự) ghi nguyên tử vào `bookings` và `booking_status_history`; booking không ở `PENDING` trả thông báo stale và không ghi đè.
2. **Catalog DB + Admin CRUD:**
   - `ConsultationCatalogService` đọc dữ liệu từ SQL Server theo locale `vi`/`en`; `bookingCount` đếm đúng `PENDING + CONFIRMED`.
   - Admin tạo, sửa, bật/tắt `is_active` cho Categories, Consultants, Packages với đầy đủ nội dung VI/EN và validate ảnh `/images/...`; gói `is_active = 0` không xuất hiện trên danh sách đặt lịch công khai nhưng booking lịch sử vẫn nguyên vẹn.
3. **Account & Role Admin:**
   - Có migration `V003__admin_account_management.sql` (idempotent, additive) thêm permission `account.manage` và `GRANT DELETE ON dbo.account_roles`.
   - Admin xem và tìm kiếm danh sách tài khoản trên `/admin/accounts`, cấp/thu hồi `STUDENT`/`ADMIN`; hệ thống từ chối nếu tự gỡ `ADMIN` của chính mình, gỡ role cuối cùng của account, hoặc gỡ `ADMIN` duy nhất còn lại.
4. **Bảo mật & Kiểm thử:**
   - Tất cả endpoint `/admin/**` trả `403` với user `STUDENT`, yêu cầu đăng nhập với Anonymous, và từ chối `POST` thiếu CSRF.
   - `./mvnw -DskipTests compile` và `./mvnw test` chạy thành công không lỗi, không có test bị skip/tắt.

---

## 10. Open Questions (Ngoài phạm vi Spec này)

- **D-01…D-03:** Quy tắc Cart & Checkout (Phase 5) — sẽ hỏi chốt trước khi làm Phase 5.
- **D-10:** KPI, khoảng ngày và định dạng export cho Reports (Phase 6) — sẽ hỏi chốt trước khi làm Phase 6.
- **Database Verification:** Lịch chạy `setup.sql`, `V002`, `V003` và `provision-admin.sql` trên SQL Server kiểm thử khi người dùng sẵn sàng DB.
