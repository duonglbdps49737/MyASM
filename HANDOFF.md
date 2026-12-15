# Handoff: CareerPath Booking Portal

Cập nhật: 2026-12-15

## 1. Trạng thái hiện tại của dự án

Dự án đang chạy ổn định trên **Spring Boot 4.2.0 / Java 17 (runtime Java 25) / Thymeleaf / SQL Server (Docker `sql-server`, port `1433`)**.

### Các phân hệ đã hoàn thiện
1. **Xác thực & Phân quyền (`/login`, `/register`, `/admin/accounts`):**
   - Đăng ký tài khoản lưu BCrypt vào `dbo.accounts`, tự gán role `STUDENT`.
   - `AccountService` nạp `ROLE_*` và permission từ DB khi đăng nhập.
   - `/admin/accounts`: tìm kiếm, cấp/thu hồi `STUDENT`/`ADMIN`, chặn tự gỡ `ADMIN` của chính mình, chặn gỡ hết role, chặn gỡ `ADMIN` cuối cùng.
2. **Catalog SQL Server & Admin Catalog CRUD (`/consultation/**`, `/admin/catalog/**`):**
   - `ConsultationCatalogService` đọc dữ liệu song ngữ VI/EN từ SQL Server (`consultation_categories`, `consultants`, `consultation_packages`, `*_translations`), đếm `bookingCount` theo `PENDING + CONFIRMED`.
   - `/admin/catalog/categories`, `/admin/catalog/consultants`, `/admin/catalog/packages`: CRUD song ngữ VI/EN + bật/tắt `is_active`.
   - **Upload ảnh từ máy cho gói tư vấn:** `ImageStorageService` kiểm tra dung lượng (≤ 2MB) và magic bytes (`PNG`, `JPG/JPEG`, `WEBP`), lưu vào `uploads/images` (đã thêm `/uploads/` vào `.gitignore`) và phục vụ qua `/images/uploads/**` trong `WebConfig`.
3. **Đặt lịch & Quản lý Booking (`/booking/**`, `/admin/bookings/**`):**
   - Student tạo booking trực tiếp một package hoặc checkout nhiều package (1 transaction: `bookings`, toàn bộ `booking_items` snapshot giá/thời lượng/tên, `booking_status_history` `PENDING`, chuyển cart sang `CONVERTED`).
   - Admin lọc theo trạng thái (`ALL / PENDING / CONFIRMED / REJECTED`), xem badge `pendingCount`, xem chi tiết + lịch sử `/admin/bookings/{id}`, xác nhận/từ chối kèm ghi chú `note` (≤ 500 ký tự).
4. **Giỏ đặt lịch & Checkout (`/cart`, `/booking/checkout`):**
   - Sinh viên thêm/xóa package active; mỗi package xuất hiện tối đa một lần trong giỏ.
   - Một checkout tạo một booking nhiều item với ngày/giờ/ghi chú riêng từng item; status và quyết định Admin chung ở cấp booking.
   - Migration `V005__cart_package_uniqueness.sql` đã thêm trong workspace nhưng **chưa áp dụng lên Docker SQL Server**.
5. **Hệ thống Thông báo kiểu chuông dropdown (Student & Admin):**
   - Bảng `dbo.notifications` (`V004__notifications.sql`), `NotificationService`, `NotificationController` (`POST /notifications/{id}/read`, `POST /notifications/read-all`), `CurrentUserModelAdvice`, giao diện chuông + badge + dropdown trong `fragments/layout.html` và `site.css` (tuân thủ CSP, không inline JS/CSS).
   - Tự sinh thông báo song ngữ VI/EN khi: Student đặt lịch mới (báo Admin & Student), Admin xác nhận/từ chối (báo Student), Admin đổi role tài khoản (báo user đó), Admin tạo gói tư vấn mới đang hiển thị (báo Student).
6. **Trang chi tiết gói tư vấn (`/consultation/detail/{id}`):**
   - Đã nâng cấp bố cục 2 cột trong `templates/consultation/detail.html`: hero tổng quan, thống kê nhanh, lộ trình 3 bước, mô tả chủ đề, thẻ chuyên viên và sidebar đặt lịch sticky.
7. **Ràng buộc khung giờ tư vấn & Quyền xác nhận của Chuyên viên (`BOOKING-SLOT-01`):**
   - Chuẩn hóa `ConsultationTimeSlot` + `Clock` (`Asia/Ho_Chi_Minh`) chặn khung giờ đã đạt/vượt mốc bắt đầu trong ngày hôm nay.
   - Chống double-booking cho cả `/booking/save` lẫn `/booking/checkout` (bao gồm trùng nội bộ giỏ và trùng DB với `PENDING`/`CONFIRMED`) bằng khóa bi quan `PESSIMISTIC_WRITE` trên `consultants` theo `id` tăng dần; `REJECTED` giải phóng khung giờ ngay lập tức.
   - Checkout giỏ hàng chứa nhiều chuyên viên tự tách thành 1 booking riêng cho từng chuyên viên trong cùng transaction.
   - Cưỡng chế quyền `CONFIRMED` thuộc `CONSULTANT` (`BookingDecisionResult`); `ADMIN` giám sát & `REJECTED` (chỉ fallback `CONFIRMED` khi chuyên viên chưa gắn tài khoản `account_id IS NULL`), giao diện `/admin/bookings` tự ẩn nút `CONFIRMED` với các booking chờ chuyên viên duyệt.
   - Bổ sung `GET /booking/occupied-slots` (yêu cầu `ROLE_STUDENT`) + `static/js/booking-slots.js` tuân thủ CSP đánh dấu/disable slot đã kín và quá giờ trên form đặt lịch & checkout.
   - Migration additive `database/migrations/V008__booking_slot_index.sql` tạo index `IX_booking_items_consultant_date_time(consultant_id, preferred_date, preferred_time)` — áp dụng lên SQL Server bằng `./database/apply-migrations.sh`.

---

## 2. Trạng thái Database (`CareerPath`)

- Container Docker `sql-server` (`mcr.microsoft.com/mssql/server:2022-latest`, port `1433`) đã chạy các script:
  - `database/setup.sql`
  - `database/migrations/V002__careerpath_full_domain.sql`
  - `database/migrations/V003__admin_account_management.sql`
  - `database/migrations/V004__notifications.sql`
- Migration `database/migrations/V005__cart_package_uniqueness.sql` cần chạy trên database kiểm thử trước khi dùng Cart.
- Database `CareerPath` hiện có **17 bảng** (đủ RBAC, Catalog VI/EN seed, Cart nền, Booking + History, Notifications) và user `careerpath_app` đã được map đầy đủ quyền.
- Tài khoản `leba192345@gmail.com` đã được cấp cả `STUDENT` và `ADMIN`.
- Thông tin `DB_USERNAME` / `DB_PASSWORD` chạy local đang lưu trong Run Configuration `AsmJav203Application` của IntelliJ IDEA (`.idea/workspace.xml`, không đưa vào Git).

---

## 3. Kết quả kiểm thử gần nhất

- Trước Phase 5, **70/70 tests pass** (khi truyền `DB_PASSWORD`):
  `AccountServiceTest` (5), `AdminAccountServiceTest` (5), `AdminCatalogServiceTest` (4), `BookingServiceTest` (8), `ConsultationCatalogServiceTest` (3), `ImageStorageServiceTest` (4), `NotificationServiceTest` (4), `AdminAccountControllerTest` (5), `AdminBookingControllerTest` (9), `AdminCatalogControllerTest` (15), `ConsultationControllerTest` (2), `NotificationControllerTest` (5), `AsmJav203ApplicationTests` (1).
- Trước Phase 5, `messages.properties` và `messages_en.properties` khớp **347/347** khóa. Các khóa Phase 5 được thêm song ngữ theo cặp.
- Phase 5 compile pass với `./mvnw -DskipTests compile`; không chạy test cho Phase 5.

### Tồn đọng / Việc nên làm tiếp
1. **Verify giao diện thực tế sau khi restart `AsmJav203Application` trong IntelliJ:**
   - Kiểm tra chuông thông báo cho cả Admin và Student khi đặt lịch / duyệt lịch / tạo gói mới.
   - Kiểm tra trang `/consultation/detail/{id}` và upload ảnh trên `/admin/catalog/packages`.
2. **Dọn kỹ thuật hiện có (nếu cần):**
   - `AuthControllerTest` còn 4/18 test fail pre-existing (do `AuthController` gọi `bindingResult.rejectValue(field, code)` làm `FieldError.getDefaultMessage()` là `null`, trong khi test assert `getDefaultMessage()`).
   - Chưa tạo commit Git (`git status` hiện toàn bộ file đều đang untracked).
3. **Roadmap tiếp theo (trong `tasks/plan.md` & `docs/database-foundation/open-decisions.md`):**
   - **Phase 5 — Giỏ đặt lịch & Checkout:** Code đã triển khai theo D-01…D-03; cần áp dụng V005 và xác minh UI trên SQL Server.
   - **Phase 6 — Báo cáo & Export:** Hỏi người dùng chốt `D-10` trước khi làm.

---

## 4. Prompt gợi ý cho phiên/account mới

> Đọc `HANDOFF.md`, `tasks/plan.md`, `tasks/todo.md` và `docs/database-foundation/open-decisions.md`. Phase 5 đã code và compile; database CareerPath trên Docker đã áp dụng đến V004, cần áp dụng V005 trước khi dùng Cart. D-01…D-03 đã chốt; Phase 6 còn chờ D-10. Chưa chạy test cho Phase 5.
