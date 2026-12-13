# Implementation Plan: CareerPath Website Administration (`/admin/**`)

> **Spec tham chiếu:** [`docs/specs/admin-portal-spec.md`](../docs/specs/admin-portal-spec.md)  
> **Tài liệu nền CSDL:** [`docs/database-foundation/`](../docs/database-foundation/README.md)

## Overview

Kế hoạch triển khai hoàn thiện phân hệ **Quản trị website (`/admin/**`)** theo 3 trụ cột đã duyệt trong Spec:
1. Hoàn thiện quản lý Booking (`/admin/bookings`, `/admin/bookings/{id}`) với lọc trạng thái, `pendingCount`, lịch sử thay đổi và ghi chú khi Xác nhận/Từ chối.
2. Chuyển Catalog sang SQL Server (Phase 2 của lộ trình) kèm Admin Catalog CRUD song ngữ VI/EN và cơ chế ẩn/mở lại `is_active` (`/admin/catalog/**`).
3. Quản lý Tài khoản & Phân quyền (`/admin/accounts`) cùng migration bổ sung `V003__admin_account_management.sql`.

Các phase ngoài Spec hiện tại là **Giỏ đặt lịch & Checkout** (D-01…D-03 đã chốt, triển khai ở Phase 5 bên dưới) và **Báo cáo/Export** (chờ D-10).

---

## Architecture Decisions

1. **Giữ `JdbcTemplate` + `@Transactional`, không thêm JPA/ORM:** Phù hợp với `AccountService` và `BookingService` hiện có; kiểm soát rõ query song ngữ và transaction nhiều bảng (`bookings` + `booking_status_history`, `consultation_*` + `*_translations`, `account_roles`).
2. **Tách `ConsultationCatalogService` (đọc public catalog theo locale) và `AdminCatalogService` (CRUD song ngữ):** Public catalog chỉ trả mục `is_active = 1` và tính `bookingCount` từ `bookings` (`PENDING` + `CONFIRMED`); Admin Catalog đọc đủ cả bản ghi `is_active = 0` và cả 2 ngôn ngữ `vi`/`en` để sửa trên cùng form.
3. **Loại bỏ phụ thuộc `CatalogTextService` trong template công khai:** Sau khi chuyển catalog sang DB, các template đọc trực tiếp thuộc tính đã localize từ model (`item.name`, `category.name`, `consultant.specialty`, v.v.) thay vì tra khóa cố định `catalog.package.{id}.name` trong `messages*.properties`.
4. **Migration bổ sung `V003__admin_account_management.sql` dạng additive & idempotent:** Giữ nguyên `V002` không sửa lịch sử, thêm permission `account.manage` cho `ADMIN` và cấp `GRANT DELETE ON dbo.account_roles TO [careerpath_app]`.
5. **Quy tắc an toàn phân quyền tại `AdminAccountService`:** Chặn tự gỡ `ROLE_ADMIN` của chính Admin đang thao tác, chặn bỏ hết toàn bộ role của một account, và chặn gỡ `ADMIN` nếu đó là `ADMIN` cuối cùng.

---

## Dependency Graph & Execution Order

```text
[Task 1: Baseline AccountServiceTest + V003 migration SQL]
   ├──> [Phase B: Admin Booking (Tasks 2a, 2b, 3a, 3b)]  ──(có thể song song với Phase C sau Task 1)
   ├──> [Phase C: Catalog DB Persistence (Tasks 4, 5)]
   │        └──> [Phase D: Admin Catalog CRUD (Tasks 6 -> 7, 8, 9)]
   └──> [Phase E: Admin Account/Role UI (Tasks 10 -> 11 -> 12)]
```

* **Tuần tự bắt buộc:**
  * Task 1 làm đầu tiên để unit tests hiện có pass và có `V003`.
  * Task 4 phải xong trước Task 5 (template đọc dữ liệu DB) và trước Task 6–9 (Admin Catalog CRUD).
  * Task 6 (Service/DTO) phải xong trước Tasks 7, 8, 9 (Controllers & UI cho Categories, Consultants, Packages).
  * Task 10 (Service) phải xong trước Task 11 (Controller/UI Accounts).
* **Có thể thực hiện độc lập/song song sau Task 1:** Phase B (Admin Booking), Phase C (Catalog DB), và Task 10–11 (Admin Accounts). Task 12 nối navigation/CSS chung làm cuối trước Checkpoint tổng.

---

## Phases & Checkpoints

### Phase A — Baseline & Migration Foundation
- Task 1: Đồng bộ `AccountServiceTest` với logic gán role `STUDENT` và tạo `V003__admin_account_management.sql`.

### Phase B — Admin Booking Management (`/admin/bookings`)
- Task 2a: Service & Controller cho lọc trạng thái (`status`) và ghi chú (`note` ≤ 500 ký tự) khi đổi trạng thái + unit/controller tests.
- Task 2b: Cập nhật `admin/bookings/list.html`, hiển thị badge `pendingCount`, bộ lọc và ô nhập `note` + i18n/CSS.
- Task 3a: Backend & tests cho `GET /admin/bookings/{id}` (chi tiết + lịch sử `booking_status_history`, 404 nếu không có).
- Task 3b: Giao diện `admin/bookings/detail.html` + liên kết từ `list.html` + i18n/CSS.
- **Checkpoint 1:** Biên dịch sạch và toàn bộ unit/controller tests của Auth & Admin Booking pass.

### Phase C — Catalog Persistence (SQL Server)
- Task 4: Chuyển `ConsultationCatalogService` sang SQL Server (song ngữ `vi`/`en` fallback `vi`, `bookingCount` đếm `PENDING + CONFIRMED`) + cập nhật `BookingService.create` + `ConsultationCatalogServiceTest`.
- Task 5: Cập nhật 5 template công khai đọc trực tiếp dữ liệu catalog từ model thay vì `@catalogTextService`.
- **Checkpoint 2:** Catalog & Booking dùng dữ liệu SQL Server đồng nhất; tests pass.

### Phase D — Admin Catalog CRUD (`/admin/catalog/**`)
- Task 6: DTOs (`AdminCategoryForm`, `AdminConsultantForm`, `AdminPackageForm`) + `AdminCatalogService` + `AdminCatalogServiceTest`.
- Task 7: Admin Categories CRUD (`/admin/catalog/categories`) + controller tests + template + i18n.
- Task 8: Admin Consultants CRUD (`/admin/catalog/consultants`) + controller tests + template + i18n.
- Task 9: Admin Packages CRUD (`/admin/catalog/packages`) + controller tests + template + i18n.
- **Checkpoint 3:** Toàn bộ `/admin/catalog/**` CRUD song ngữ VI/EN + toggle `is_active` pass tests bảo mật và validation.

### Phase E — Admin Accounts & Shared Navigation (`/admin/accounts`)
- Task 10: `AccountRoleSummary` + `AdminAccountService` (tìm kiếm, cấp/thu hồi role, các guard an toàn) + `AdminAccountServiceTest`.
- Task 11: `AdminAccountController` (`/admin/accounts`) + controller/security tests + `admin/accounts/list.html` + i18n.
- Task 12: Cập nhật navigation Admin trong `fragments/layout.html` và CSS hoàn chỉnh trong `site.css`.
- **Checkpoint 4 (Final):** Full compile + JUnit/MockMvc suite pass; rà soát CSP, CSRF, `ROLE_ADMIN`, và parity `messages.properties` / `messages_en.properties`.

---

## Risks and Mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| `AsmJav203ApplicationTests` (`@SpringBootTest`) fail khi chưa dựng SQL Server hoặc thiếu `DB_PASSWORD` | Med | Chạy focused tests (`-Dtest=...Test`) trong môi trường chưa có DB; ghi rõ phạm vi trong báo cáo test và giữ sẵn hướng dẫn verify với DB kiểm thử sau. |
| Template công khai gọi `@catalogTextService.packageName(id)` làm gói Admin tạo mới hiện key thô | High | Task 5 chuyển toàn bộ 5 template sang dùng field của model đã localize từ SQL Server. |
| Admin tự gỡ `ROLE_ADMIN` hoặc gỡ hết role của một tài khoản | High | Ràng buộc tại `AdminAccountService` + test unit & MockMvc riêng cho các case này. |
| Lệch khóa i18n giữa `messages.properties` và `messages_en.properties` | Low | Cập nhật song song cả 2 file trong cùng task và kiểm tra đối chiếu khóa ở Checkpoint 4. |
| Dữ liệu lịch sử booking bị ảnh hưởng khi sửa/ẩn gói tư vấn | High | Chỉ cho phép toggle `is_active`, không xóa cứng; `booking_items` giữ nguyên snapshot. |

---

## Future Roadmap (Ngoài Spec hiện tại)
- **Phase 5 — Cart & Checkout:** Code đã triển khai theo D-01…D-03; V005 còn cần áp dụng trên database trước khi dùng.
- **Phase 6 — Reports & Export:** Chờ người dùng chốt D-10.
- **DB Runtime Verification:** CareerPath đã chạy `setup.sql`, V002–V004 trên SQL Server Docker; cần áp dụng V005 và xác minh UI Cart/Checkout.

---

## Phase 5 — Cart & Checkout (D-01…D-03 đã chốt)

### Nghiệp vụ đã duyệt
- Một giỏ chứa nhiều package; checkout tạo **một booking gồm nhiều `booking_items`**.
- Trạng thái và quyết định Admin áp dụng chung cho toàn booking.
- Mỗi booking item có ngày/khung giờ riêng.
- Không có quantity; một package chỉ xuất hiện tối đa một lần trong một giỏ.

### Architecture Decisions
1. Tiếp tục dùng `JdbcTemplate` và transaction hiện có; checkout tạo booking, toàn bộ item snapshot, history `PENDING`, rồi đánh dấu giỏ `CONVERTED` trong cùng transaction.
2. Ngày/giờ/ghi chú được nhập ở checkout cho từng item và chỉ lưu thành snapshot trong `booking_items`; không lưu lịch hẹn nháp trong cart.
3. Thêm migration additive `V005__cart_package_uniqueness.sql` với unique index `(cart_id, package_id)`; không thêm cột quantity.
4. Cart item chỉ thêm package đang active; checkout kiểm tra lại tất cả package còn active và lấy giá/tên/chuyên viên mới nhất trong transaction trước khi ghi snapshot.
5. Các trang Student/Admin hiển thị đủ item của booking; thao tác status và notification vẫn chỉ phát một lần theo booking.

### Tasks & Checkpoints
- Task 5.1: Thêm migration V005 bảo đảm một package tối đa một lần trong mỗi giỏ.
- Task 5.2: Cart service/controller và trang giỏ: xem, thêm package, xóa item; thêm điểm vào giỏ ở trang package và navigation.
- Task 5.3: Checkout form song ngữ nhập ngày/giờ/ghi chú cho từng item; xác thực và tạo một booking nhiều item trong transaction.
- Task 5.4: Cập nhật BookingService, model và trang Student/Admin để đọc/hiển thị nhiều item; status/history/notification dùng chung booking.
- Task 5.5: Đồng bộ `open-decisions.md`, data model, scope, checklist và handoff; giữ parity i18n.
- Checkpoint: `./mvnw -DskipTests compile`; rà soát transaction, quyền sở hữu cart, CSRF, package active và mọi chỗ render booking.
