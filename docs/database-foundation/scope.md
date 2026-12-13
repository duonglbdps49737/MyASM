# Phạm vi nghiệp vụ cho thiết kế CSDL CareerPath

## Chức năng đã có trong nền repo ban đầu

| Module | Hành vi đã thấy | Tình trạng dữ liệu |
|---|---|---|
| Account | Đăng ký, đăng nhập, đăng xuất; email duy nhất; mật khẩu BCrypt; người dùng nhận role `STUDENT`. | `dbo.accounts` trong SQL Server. |
| Catalog | Danh sách/chi tiết gói; tìm theo từ khóa, category, khoảng giá; package active/featured/popular; giao diện VI/EN. | Category, consultant, package và bản dịch đọc từ SQL Server. |
| Booking | Sinh viên đăng nhập gửi yêu cầu một hoặc nhiều package; mỗi item có lịch/ghi chú riêng; xem booking của tài khoản mình. | SQL Server qua `BookingService`; mỗi booking có một status header và các item snapshot. |

### Dữ liệu booking và validate hiện có

- `packageId`, `consultantId`: bắt buộc, số dương; controller xác minh ID tồn tại và consultant được chọn thuộc package.
- `fullName`: bắt buộc, tối đa 100 ký tự; `preferredDate`: bắt buộc, hôm nay hoặc tương lai.
- `preferredTime`: bắt buộc; `note`: tối đa 255 ký tự; email được lấy từ Principal, không tin email gửi từ browser.
- Form booking lưu người gửi, email, package, consultant, ngày/giờ, ghi chú và ngày tạo. Code hiện tại thêm status `PENDING` cùng snapshot package/consultant/price và lịch sử trạng thái.

## Tiến độ chức năng trong workspace

| Module | Trạng thái code | Điều kiện / phần còn thiếu |
|---|---|---|
| Account/RBAC | Đọc role/permission DB; đăng ký mới gán `STUDENT`; `/admin/**` yêu cầu `ADMIN`. | Database CareerPath đã chạy V002/V003; permission được nạp thành authority và route Admin kiểm tra role. |
| Booking Student | Tạo booking, item và `PENDING` history trong một transaction; danh sách theo account email và hiển thị mọi item/status. | Cần V002; checkout cart nhiều package dùng cùng một trạng thái booking. |
| Booking Admin | `/admin/bookings` liệt kê và POST confirm/reject; chỉ `PENDING` được đổi; history ghi cùng transaction. | V002 đã áp dụng; cần role Admin từ provisioning. Status chung cho mọi item trong một booking. |
| Catalog | UI đọc catalog song ngữ từ SQL Server; Admin có CRUD và upload ảnh. | Dữ liệu cần V002; upload ảnh lưu trong `uploads/images`. |
| Cart | Sinh viên thêm/xóa package, một package tối đa một lần; checkout tạo một booking nhiều item với lịch riêng. | Cần áp dụng thêm V005 để bật unique index; gói bị archive không thể checkout. |
| Reports | Chưa có controller/service/UI. | Chờ chốt D-10 trước Phase 6. |

## Lộ trình được README nêu (Y2/Y3)

- Giỏ đặt lịch.
- Trang quản trị.
- Báo cáo.
- Phân quyền nâng cao.

Các quyết định cart/checkout D-01…D-03 đã được chốt; yêu cầu báo cáo D-10 vẫn còn mở.

## Nghiệp vụ được người dùng xác nhận trong phiên này

- CSDL cần bao phủ toàn bộ roadmap trên, không chỉ booking hiện tại.
- Booking và trạng thái phải bền vững trong SQL Server.
- Admin có thể chuyển `PENDING` thành `CONFIRMED` hoặc `REJECTED`.
- Sinh viên chỉ xem booking của tài khoản mình và trạng thái mới nhất.
- Cart nhiều package checkout thành một booking; mỗi item có lịch riêng, không có quantity và không package trùng.

## Tiêu chí nền tảng

1. Booking tồn tại sau khi ứng dụng khởi động lại và liên kết được với account, package, consultant.
2. Admin route được bảo vệ bằng role/permission; đăng ký công khai chỉ cấp role Student.
3. Giao dịch đổi trạng thái booking và ghi lịch sử trạng thái phải nguyên tử.
4. Dữ liệu catalog hỗ trợ trạng thái active và giao diện VI/EN mà không phụ thuộc ID cố định trong message key.
5. Báo cáo đọc từ booking/item/status đã lưu; không duy trì số liệu tổng hợp sai lệch với dữ liệu gốc.

## Ngoài phạm vi đang có căn cứ

Thanh toán/hoàn tiền, hóa đơn, đánh giá, hủy booking, gửi email, đặt lịch theo lịch rảnh và nhiều chuyên viên cho một package chưa xuất hiện trong đặc tả repo. Không thiết kế các bảng nghiệp vụ này cho tới khi được xác nhận.

## Xác minh hiện tại

Phase 5 đã compile thành công bằng `./mvnw -DskipTests compile`. V005 là migration cần chạy trên database CareerPath; chưa kiểm thử luồng Cart/Checkout qua trình duyệt.
