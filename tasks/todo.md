# Task Checklist: CareerPath Website Administration (`/admin/**`)

> **Spec:** [`docs/specs/admin-portal-spec.md`](../docs/specs/admin-portal-spec.md)  
> **Plan:** [`tasks/plan.md`](plan.md)

## Đã có trước Spec này
- [x] `database/migrations/V002__careerpath_full_domain.sql` & `database/provision-admin.sql`
- [x] `AccountService` gán `STUDENT` khi đăng ký và load role/permission DB khi login
- [x] `SecurityConfig` bảo vệ `/admin/**` bằng `ROLE_ADMIN`
- [x] `BookingService` & `AdminBookingController` nền tảng (`GET /admin/bookings`, `POST /admin/bookings/{id}/status`)

---

## Phase A — Baseline & Migration Foundation

- [x] **Task 1: Đồng bộ `AccountServiceTest` và tạo `V003__admin_account_management.sql`**
  - **Acceptance:**
    - `AccountServiceTest` stub câu lệnh `INSERT INTO dbo.account_roles` trả về `1` và có thêm test cho `loadUserByUsername` nạp đúng `ROLE_*` và permission.
    - Tạo `database/migrations/V003__admin_account_management.sql` (idempotent, additive): thêm permission `account.manage`, gán cho `ADMIN`, và `GRANT DELETE ON dbo.account_roles TO [careerpath_app]` khi principal tồn tại.
  - **Verify:** `./mvnw test -Dtest=AccountServiceTest,AuthControllerTest` pass và `./mvnw -DskipTests compile` pass.
  - **Dependencies:** None
  - **Files:** `src/test/java/poly/asmjav203/service/AccountServiceTest.java`, `database/migrations/V003__admin_account_management.sql` (Scope: S)

---

## Phase B — Admin Booking Management (`/admin/bookings`)

- [x] **Task 2a: Service & Controller cho lọc trạng thái và ghi chú xử lý booking**
  - **Acceptance:**
    - `BookingService.findAll(BookingStatus statusFilter)` lọc đúng khi có `statusFilter` và trả toàn bộ khi `null`.
    - `BookingService.updateStatus(long bookingId, BookingStatus targetStatus, String note, String adminEmail)` trim `note` (chuỗi rỗng thành `NULL`), từ chối `note` > 500 ký tự, và ghi `note` vào `dbo.booking_status_history` trong cùng transaction.
    - `AdminBookingController` nhận `@RequestParam(required = false) BookingStatus status` ở `GET /admin/bookings` và `note` ở `POST /admin/bookings/{id}/status`; có unit & MockMvc security/validation tests.
  - **Verify:** `./mvnw test -Dtest=BookingServiceTest,AdminBookingControllerTest` pass.
  - **Dependencies:** Task 1
  - **Files:** `src/main/java/poly/asmjav203/service/BookingService.java`, `src/main/java/poly/asmjav203/controller/AdminBookingController.java`, `src/test/java/poly/asmjav203/service/BookingServiceTest.java`, `src/test/java/poly/asmjav203/controller/AdminBookingControllerTest.java` (Scope: M)

- [x] **Task 2b: Giao diện bộ lọc, badge `pendingCount` và form ghi chú ở `/admin/bookings`**
  - **Acceptance:**
    - `admin/bookings/list.html` hiển thị số lượng `pendingCount`, thanh lọc trạng thái (`ALL / PENDING / CONFIRMED / REJECTED`), và input `note` (maxlength 500) cho thao tác Confirm/Reject trên booking `PENDING`.
    - Đầy đủ nhãn song ngữ VI/EN và style hợp lệ CSP trong `site.css`.
  - **Verify:** `./mvnw -DskipTests compile` và `./mvnw test -Dtest=AdminBookingControllerTest` pass.
  - **Dependencies:** Task 2a
  - **Files:** `src/main/resources/templates/admin/bookings/list.html`, `src/main/resources/messages.properties`, `src/main/resources/messages_en.properties`, `src/main/resources/static/css/site.css` (Scope: M)

- [x] **Task 3a: Backend & tests cho trang chi tiết booking và lịch sử trạng thái (`/admin/bookings/{id}`)**
  - **Acceptance:**
    - Tạo `BookingDetail` và `BookingStatusHistoryEntry`; `BookingService.findDetailById(long id)` trả `Optional<BookingDetail>` kèm danh sách `booking_status_history` (join `accounts` lấy người đổi).
    - `GET /admin/bookings/{id}` trả view `admin/bookings/detail` với dữ liệu đầy đủ, hoặc `404` khi không tìm thấy.
  - **Verify:** `./mvnw test -Dtest=BookingServiceTest,AdminBookingControllerTest` pass.
  - **Dependencies:** Task 2a
  - **Files:** `src/main/java/poly/asmjav203/model/BookingDetail.java`, `src/main/java/poly/asmjav203/model/BookingStatusHistoryEntry.java`, `src/main/java/poly/asmjav203/service/BookingService.java`, `src/main/java/poly/asmjav203/controller/AdminBookingController.java`, `src/test/java/poly/asmjav203/controller/AdminBookingControllerTest.java` (Scope: M)

- [x] **Task 3b: Giao diện chi tiết booking & lịch sử trạng thái**
  - **Acceptance:**
    - `admin/bookings/detail.html` hiển thị thông tin liên hệ, gói/chuyên viên snapshot, ngày giờ, ghi chú, bảng lịch sử trạng thái và form Confirm/Reject kèm ghi chú nếu đang `PENDING`.
    - `admin/bookings/list.html` có nút/link xem chi tiết tới `/admin/bookings/{id}`; đầy đủ nhãn VI/EN.
  - **Verify:** `./mvnw -DskipTests compile` và `./mvnw test -Dtest=AdminBookingControllerTest` pass.
  - **Dependencies:** Task 3a, Task 2b
  - **Files:** `src/main/resources/templates/admin/bookings/detail.html`, `src/main/resources/templates/admin/bookings/list.html`, `src/main/resources/messages.properties`, `src/main/resources/messages_en.properties`, `src/main/resources/static/css/site.css` (Scope: M)

### Checkpoint 1 (Sau Tasks 1–3b)
- [x] `./mvnw test -Dtest=AccountServiceTest,AuthControllerTest,BookingServiceTest,AdminBookingControllerTest` pass 100%.

---

## Phase C — Catalog Persistence (SQL Server)

- [x] **Task 4: Chuyển `ConsultationCatalogService` sang SQL Server và cập nhật `BookingService.create`**
  - **Acceptance:**
    - `ConsultationCatalogService` truy vấn `consultation_categories`, `consultants`, `consultation_packages` + `*_translations` theo `LocaleContextHolder.getLocale().getLanguage()` (mặc định/fallback `vi`).
    - Các truy vấn công khai lọc `is_active = 1`; `bookingCount` đếm từ `dbo.bookings` + `dbo.booking_items` với `status IN ('PENDING', 'CONFIRMED')`.
    - `BookingService.create(...)` lưu `consultationPackage.getName()` thay cho `catalogTextService.packageName(...)`.
  - **Verify:** `./mvnw test -Dtest=ConsultationCatalogServiceTest,BookingServiceTest` pass.
  - **Dependencies:** Task 1
  - **Files:** `src/main/java/poly/asmjav203/service/ConsultationCatalogService.java`, `src/main/java/poly/asmjav203/service/BookingService.java`, `src/test/java/poly/asmjav203/service/ConsultationCatalogServiceTest.java`, `src/test/java/poly/asmjav203/service/BookingServiceTest.java` (Scope: M)

- [x] **Task 5: Cập nhật các template công khai đọc trực tiếp dữ liệu catalog đã localize từ model**
  - **Acceptance:**
    - `home/index.html`, `consultation/list.html`, `consultation/detail.html`, `booking/form.html`, `fragments/package-card.html` dùng trực tiếp field của model (`name`, `description`, `category.name`, `specialty`, `introduction`) thay cho `@catalogTextService.*`.
    - Các gói Admin thêm mới từ DB hiển thị đúng tên/mô tả VI/EN thay vì hiện message key thô.
  - **Verify:** `./mvnw -DskipTests compile` pass; kiểm tra grep không còn gọi `@catalogTextService` trong `src/main/resources/templates/`.
  - **Dependencies:** Task 4
  - **Files:** `src/main/resources/templates/home/index.html`, `src/main/resources/templates/consultation/list.html`, `src/main/resources/templates/consultation/detail.html`, `src/main/resources/templates/booking/form.html`, `src/main/resources/templates/fragments/package-card.html` (Scope: M)

### Checkpoint 2 (Sau Tasks 4–5)
- [x] `./mvnw -DskipTests compile` và `./mvnw test -Dtest=ConsultationCatalogServiceTest,BookingServiceTest,AccountServiceTest,AdminBookingControllerTest` pass 100%.

---

## Phase D — Admin Catalog CRUD (`/admin/catalog/**`)

- [x] **Task 6: DTOs và `AdminCatalogService` cho CRUD danh mục, chuyên viên, gói tư vấn song ngữ VI/EN**
  - **Acceptance:**
    - `AdminCategoryForm`, `AdminConsultantForm`, `AdminPackageForm` có Jakarta Validation cho trường chung và đủ cả 2 bộ trường `Vi` / `En`; `AdminPackageForm` validate `imageUrl` bắt đầu bằng `/images/` và không chứa `..`.
    - `AdminCatalogService` hỗ trợ list all (cả inactive), get form edit (VI+EN), `@Transactional` save/update bảng chính + `vi`/`en` trong `*_translations`, toggle `is_active`, và bắt lỗi trùng `code`.
  - **Verify:** `./mvnw test -Dtest=AdminCatalogServiceTest` pass.
  - **Dependencies:** Task 4
  - **Files:** `src/main/java/poly/asmjav203/model/AdminCategoryForm.java`, `src/main/java/poly/asmjav203/model/AdminConsultantForm.java`, `src/main/java/poly/asmjav203/model/AdminPackageForm.java`, `src/main/java/poly/asmjav203/service/AdminCatalogService.java`, `src/test/java/poly/asmjav203/service/AdminCatalogServiceTest.java` (Scope: M)

- [x] **Task 7: Admin Categories CRUD (`/admin/catalog/categories`)**
  - **Acceptance:**
    - `AdminCatalogController` có `GET /admin/catalog/categories`, `GET /admin/catalog/categories/{id}/edit`, `POST /admin/catalog/categories`, `POST /admin/catalog/categories/{id}/toggle-active`.
    - Template `admin/catalog/categories.html` cho phép xem, thêm/sửa song ngữ VI/EN, bật/tắt `is_active`; MockMvc test xác nhận `ROLE_ADMIN`, `403` cho `STUDENT`, CSRF và lỗi validation/trùng `code`.
  - **Verify:** `./mvnw test -Dtest=AdminCatalogControllerTest` pass.
  - **Dependencies:** Task 6
  - **Files:** `src/main/java/poly/asmjav203/controller/AdminCatalogController.java`, `src/test/java/poly/asmjav203/controller/AdminCatalogControllerTest.java`, `src/main/resources/templates/admin/catalog/categories.html`, `src/main/resources/messages.properties`, `src/main/resources/messages_en.properties` (Scope: M)

- [x] **Task 8: Admin Consultants CRUD (`/admin/catalog/consultants`)**
  - **Acceptance:**
    - Bổ sung routes `/admin/catalog/consultants` (list, edit, save, toggle-active) vào `AdminCatalogController` và template `admin/catalog/consultants.html`.
    - MockMvc test kiểm tra validation VI/EN (`specialtyVi/En`, `introductionVi/En`), bảo mật `ROLE_ADMIN` và CSRF.
  - **Verify:** `./mvnw test -Dtest=AdminCatalogControllerTest` pass.
  - **Dependencies:** Task 7
  - **Files:** `src/main/java/poly/asmjav203/controller/AdminCatalogController.java`, `src/test/java/poly/asmjav203/controller/AdminCatalogControllerTest.java`, `src/main/resources/templates/admin/catalog/consultants.html`, `src/main/resources/messages.properties`, `src/main/resources/messages_en.properties` (Scope: M)

- [x] **Task 9: Admin Packages CRUD (`/admin/catalog/packages`)**
  - **Acceptance:**
    - Bổ sung routes `/admin/catalog/packages` (list, edit, save, toggle-active) vào `AdminCatalogController` và template `admin/catalog/packages.html`.
    - Form hỗ trợ chọn category, consultant, giá, thời lượng, ảnh `/images/*.svg` (preset + đường dẫn `/images/...`), `active`, `featured`, tên & mô tả VI/EN.
  - **Verify:** `./mvnw test -Dtest=AdminCatalogControllerTest` pass.
  - **Dependencies:** Task 8
  - **Files:** `src/main/java/poly/asmjav203/controller/AdminCatalogController.java`, `src/test/java/poly/asmjav203/controller/AdminCatalogControllerTest.java`, `src/main/resources/templates/admin/catalog/packages.html`, `src/main/resources/messages.properties`, `src/main/resources/messages_en.properties` (Scope: M)

### Checkpoint 3 (Sau Tasks 6–9)
- [x] `./mvnw test -Dtest=AdminCatalogServiceTest,AdminCatalogControllerTest,ConsultationCatalogServiceTest` pass 100%.

---

## Phase E — Admin Accounts, Roles & Shared Navigation

- [x] **Task 10: Service & Tests cho Quản lý Tài khoản & Phân quyền (`AdminAccountService`)**
  - **Acceptance:**
    - `AccountRoleSummary` chứa `id`, `email`, `fullName`, `createdAt`, `roles` (`Set<String>`).
    - `AdminAccountService.findAll(String keyword)` lọc theo email/họ tên.
    - `AdminAccountService.updateRoles(long accountId, Set<String> roleCodes, String currentAdminEmail)` chạy trong `@Transactional`; từ chối nếu: tập role rỗng, tự gỡ `ADMIN` của `currentAdminEmail`, hoặc gỡ `ADMIN` cuối cùng của hệ thống.
  - **Verify:** `./mvnw test -Dtest=AdminAccountServiceTest` pass.
  - **Dependencies:** Task 1
  - **Files:** `src/main/java/poly/asmjav203/model/AccountRoleSummary.java`, `src/main/java/poly/asmjav203/service/AdminAccountService.java`, `src/test/java/poly/asmjav203/service/AdminAccountServiceTest.java` (Scope: M)

- [x] **Task 11: Controller & UI Quản lý Tài khoản (`/admin/accounts`)**
  - **Acceptance:**
    - `AdminAccountController`: `GET /admin/accounts?keyword=...`, `POST /admin/accounts/{id}/roles`.
    - `admin/accounts/list.html` hiển thị bảng tài khoản, form tìm kiếm, checkbox role `STUDENT`/`ADMIN` và thông báo thành công/lỗi rõ ràng.
    - MockMvc tests xác nhận `ROLE_ADMIN`, `403` cho `STUDENT`, CSRF và xử lý lỗi self-demotion / last-admin / empty-roles.
  - **Verify:** `./mvnw test -Dtest=AdminAccountControllerTest` pass.
  - **Dependencies:** Task 10
  - **Files:** `src/main/java/poly/asmjav203/controller/AdminAccountController.java`, `src/test/java/poly/asmjav203/controller/AdminAccountControllerTest.java`, `src/main/resources/templates/admin/accounts/list.html`, `src/main/resources/messages.properties`, `src/main/resources/messages_en.properties` (Scope: M)

- [x] **Task 12: Cập nhật điều hướng Admin (`layout.html`) và CSS (`site.css`)**
  - **Acceptance:**
    - Menu Admin trong `fragments/layout.html` (sidebar & account dropdown) có đủ 3 mục: `/admin/bookings`, `/admin/catalog/packages`, `/admin/accounts` (chỉ hiện khi `isAdmin`).
    - Các bảng, bộ lọc, sub-nav catalog và form Admin trong `site.css` nhất quán với giao diện hiện tại ở cả desktop và mobile; không có inline style/script.
  - **Verify:** `./mvnw -DskipTests compile` và chạy toàn bộ suite test đã viết (`AccountServiceTest,AuthControllerTest,BookingServiceTest,AdminBookingControllerTest,ConsultationCatalogServiceTest,AdminCatalogServiceTest,AdminCatalogControllerTest,AdminAccountServiceTest,AdminAccountControllerTest`).
  - **Dependencies:** Task 3b, Task 5, Task 9, Task 11
  - **Files:** `src/main/resources/templates/fragments/layout.html`, `src/main/resources/static/css/site.css`, `src/main/resources/messages.properties`, `src/main/resources/messages_en.properties` (Scope: S)

### Checkpoint 4 — Final Verification
- [x] Tất cả unit & controller tests thuộc phạm vi Admin/Catalog/AccountService (52 tests) pass không skip/không lỗi; đối chiếu key `messages.properties` == `messages_en.properties` khớp 100%; CSP sạch. (Lưu ý: `AuthControllerTest` có 4 lỗi pre-existing về `defaultMessage` và `AsmJav203ApplicationTests` cần SQL Server nên chưa chạy trong đợt không DB).
- [x] Khi người dùng sẵn sàng SQL Server kiểm thử: đã chạy `setup.sql`, `V002`, `V003`, cấp `ADMIN` cho `leba192345@gmail.com`, và xác minh `AsmJav203ApplicationTests` (1/1 pass), live HTTP endpoints VI/EN từ SQL Server, cùng `RegistrationPageIT` (1/1 pass, headless Chrome).

---

## Phase 5 — Cart & Checkout (D-01…D-03 đã chốt)

- [x] **Task 5.1: Migration giữ mỗi package một lần trong giỏ**
  - **Acceptance:** V005 additive/idempotent; unique `(cart_id, package_id)`; không thêm quantity.
  - **Verify:** Đọc lại script và kiểm tra không thay đổi/xóa dữ liệu giỏ.
  - **Files:** `database/migrations/V005__cart_package_uniqueness.sql` (Scope: S)

- [x] **Task 5.2: Quản lý giỏ hàng**
  - **Acceptance:** Sinh viên xem giỏ của chính mình, thêm package active, xóa item; thao tác thêm trùng không tạo dòng thứ hai; form có CSRF; có link từ catalog/detail/navigation.
  - **Verify:** `./mvnw -DskipTests compile`; rà soát mọi truy vấn cart giới hạn theo account hiện tại.
  - **Files:** Cart model/service/controller, `cart/list.html`, `layout.html`, package templates, i18n/CSS (Scope: L)

- [x] **Task 5.3: Checkout nhiều item**
  - **Acceptance:** Một lần submit tạo một booking nhiều item; mỗi item nhập ngày/giờ/ghi chú riêng; giá/tên/chuyên viên snapshot từ DB; tạo status history và chuyển cart `CONVERTED` trong cùng transaction; chặn cart rỗng hoặc package inactive.
  - **Verify:** `./mvnw -DskipTests compile`; rà soát transaction và các nhánh validation/redirect.
  - **Files:** Checkout form/model/controller/service, BookingService, i18n/CSS (Scope: L)

- [x] **Task 5.4: Hiển thị booking nhiều item**
  - **Acceptance:** Danh sách Student, Admin list/detail hiển thị mọi item; một thay đổi trạng thái/history/notification áp dụng một lần cho cả booking; giữ cách đọc booking hiện tại một item.
  - **Verify:** `./mvnw -DskipTests compile`; rà soát các query join booking/item không nhân đôi booking cấp header.
  - **Files:** Booking models/service, `booking/list.html`, `admin/bookings/list.html`, `admin/bookings/detail.html`, i18n/CSS (Scope: L)

- [x] **Task 5.5: Đồng bộ tài liệu và checkpoint**
  - **Acceptance:** D-01…D-03 ghi trạng thái đã chốt; ERD/scope/checklist/handoff phản ánh Cart & Checkout đã triển khai; VI/EN parity được giữ.
  - **Verify:** `./mvnw -DskipTests compile` pass; added VI/EN keys in pairs; manually reviewed updated project docs. Tests were not run in this phase.
  - **Dependencies:** Tasks 5.1–5.4
