# Handoff CareerPath — Database Foundation

Ngày cập nhật: 2026-12-12

> Trạng thái mới nhất: xem [`HANDOFF.md`](../../HANDOFF.md), [`tasks/plan.md`](../../tasks/plan.md) và [`tasks/todo.md`](../../tasks/todo.md). Các nội dung dưới đây thay thế snapshot cũ ngày 2026-12-11.

## Trạng thái hiện tại

- SQL Server Docker `CareerPath` đã áp dụng `database/setup.sql` và các migration V002–V004.
- Phase 5 Cart/Checkout đã triển khai trong code theo các quyết định D-01…D-03:
  - Một cart có nhiều package; checkout tạo một booking nhiều item với status chung.
  - Ngày/giờ/ghi chú được nhập riêng theo từng item ở checkout.
  - Không có quantity; mỗi package tối đa một lần trong cart.
- `database/migrations/V005__cart_package_uniqueness.sql` đã có nhưng chưa áp dụng trên DB; cần chạy trước khi dùng Cart.
- `./mvnw -DskipTests compile` pass sau Phase 5. Chưa chạy test Phase 5 hoặc xác minh UI qua trình duyệt.
- Catalog SQL Server, Admin Catalog, Accounts/RBAC, Admin Booking và notifications đã có trong code; Phase 6 Reports/Export chờ D-10.

## Tiếp tục

1. Áp dụng V005 trên database kiểm thử CareerPath.
2. Khởi động ứng dụng và kiểm tra thêm package, xóa item, lịch riêng từng item, checkout nhiều item, và Admin duyệt/từ chối booking.
3. Khi bắt đầu Phase 6, hỏi người dùng chốt KPI, khoảng ngày và định dạng export theo D-10.

Không ghi credentials vào Git. Không chạy migration lên database production.
