# CareerPath — cơ sở thiết kế CSDL

## Mục đích

Gói này lưu bối cảnh, phạm vi, mô hình dữ liệu và trạng thái code/schema CareerPath. Trạng thái mới nhất nằm trong [HANDOFF.md](../../HANDOFF.md); file này giữ hướng dẫn chi tiết về schema và các quyết định nghiệp vụ.

## Trạng thái đã xác nhận

- Phạm vi mong muốn là toàn bộ lộ trình chức năng được README dự án nhắc đến.
- Booking và trạng thái phải được lưu bền vững trong SQL Server.
- Admin có thể chuyển booking từ `PENDING` sang `CONFIRMED` hoặc `REJECTED`; sinh viên xem được trạng thái của booking mình gửi.
- D-01…D-03 đã chốt: cart nhiều package checkout thành một booking nhiều item với status chung; lịch riêng từng item; không quantity và không package trùng trong một cart.

## Nền repo trước thay đổi

- Java 17, Spring Boot 4.2.0, Maven, SQL Server.
- `database/setup.sql` tạo `dbo.accounts`; account đã được lưu trong SQL Server.
- Danh mục, chuyên viên, gói tư vấn nằm trong `ConsultationCatalogService`; booking ban đầu nằm trong `InMemoryBookingService`.
- README nêu giỏ đặt lịch, trang quản trị, báo cáo và phân quyền nâng cao thuộc lộ trình Y2/Y3, nhưng chưa đặc tả chi tiết.

## Tiến độ code hiện tại

- Database CareerPath đã chạy `setup.sql` và V002–V004. Migration [`V005__cart_package_uniqueness.sql`](../../database/migrations/V005__cart_package_uniqueness.sql) bổ sung unique index cho cart; cần áp dụng trước khi dùng Cart trên DB.
- `database/provision-admin.sql` gán `ADMIN` cho account đã đăng ký; không chứa credential mặc định.
- `AccountService` đọc role/permission từ DB và đăng ký account mới với role `STUDENT`. Việc này yêu cầu schema V002.
- `BookingService` tạo booking một hoặc nhiều item và history `PENDING` trong transaction; Student chỉ xem booking của tài khoản mình.
- Admin booking UI/controller ở `/admin/bookings` cho role `ADMIN`; status chỉ chuyển một lần từ `PENDING` sang `CONFIRMED` hoặc `REJECTED`, có ghi history trong transaction.
- Catalog dùng SQL Server, Admin có CRUD song ngữ; Cart/Checkout đã có service/controller/UI. Reports/export chưa triển khai và chờ D-10.
- Phase 5 compile thành công với `./mvnw -DskipTests compile`; chưa chạy test Phase 5 và chưa áp dụng V005 vào database.

## Tài liệu

- [Phạm vi và nghiệp vụ](scope.md)
- [Mô hình dữ liệu và ERD đề xuất](data-model.md)
- [Quyết định còn mở](open-decisions.md)
- [Migration schema SQL Server](../../database/migrations/V002__careerpath_full_domain.sql)
- [Cấp role Admin](../../database/provision-admin.sql)
- [Kế hoạch triển khai](../../tasks/plan.md) và [danh sách việc](../../tasks/todo.md)
- [Bàn giao sang account/phiên khác](HANDOFF-ACCOUNT-MOVE.md)

## Hướng dẫn tiếp tục ở phiên khác

1. Đọc `HANDOFF-ACCOUNT-MOVE.md`, file này và các mục D-01…D-11 trong `open-decisions.md`.
2. Chạy V005 trên database CareerPath kiểm thử trước khi mở luồng Cart.
3. Xác minh Cart/Checkout trên giao diện với tài khoản Student và xử lý cùng booking ở trang Admin.
4. Chốt D-10 trước khi bắt đầu Phase 6 Reports/Export.

Có thể gửi prompt sau cho phiên/account mới:

> Đọc `HANDOFF.md`, `tasks/plan.md`, `tasks/todo.md`, `docs/database-foundation/open-decisions.md` và `data-model.md`. CareerPath đã chạy `setup.sql`, V002–V004 trên Docker SQL Server; Phase 5 Cart/Checkout đã triển khai theo D-01…D-03, còn cần áp dụng V005 và xác minh giao diện. Không chạy test trừ khi được yêu cầu. D-10 vẫn mở cho Phase 6.

## Ranh giới

- V005 là DDL additive cần chạy trên database kiểm thử trước khi sử dụng Cart; xem root `HANDOFF.md` để biết trạng thái mới nhất.
- Chưa xác nhận thanh toán, hoàn tiền, lịch rảnh chuyên viên, hủy booking, đánh giá hoặc gửi notification; không tự thêm các nghiệp vụ đó.
- Không lưu mật khẩu dạng rõ; tài khoản Admin cần được provision an toàn, không hard-code credential trong repo.
