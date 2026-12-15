# Câu hỏi nghiệp vụ và giả định cần duyệt

Các mục dưới đây ghi lại cả quyết định đã chốt và những câu hỏi còn mở để tránh biến suy đoán thành yêu cầu.

| ID | Câu hỏi nghiệp vụ | Đề xuất / quyết định | Ảnh hưởng schema |
|---|---|---|---|
| D-01 | Giỏ có chứa nhiều package không? Checkout tạo một booking nhiều item hay một booking/package? | **Đã chốt:** một giỏ có nhiều package; checkout tạo một booking nhiều `booking_items`; Admin duyệt/từ chối booking chung. | Cart/booking cardinality; trạng thái ở booking header. |
| D-02 | Ngày/giờ hẹn áp dụng cho toàn booking hay từng package? | **Đã chốt:** mỗi package có ngày/giờ riêng, lưu trên `booking_items`; người dùng nhập ở checkout. | Vị trí `preferred_date/time` đã có trên `booking_items`. |
| D-03 | Có quantity cho package không? | **Đã chốt:** không quantity; mỗi package chỉ xuất hiện một lần trong một giỏ. | Unique `(cart_id, package_id)`; không thêm cột quantity. |
| D-04 | Ai được provision Admin và có vai trò nào ngoài Student/Admin? | Hiện có `database/provision-admin.sql`: operator cấp ADMIN cho account đã đăng ký; registration chỉ gán STUDENT. Vai trò khác chưa có căn cứ. | Account-role assignment, provisioning access/process. |
| D-05 | Admin được phép trạng thái nào và có thể đổi kết quả đã xác nhận không? | Quy tắc đã xác nhận: `PENDING → CONFIRMED` hoặc `PENDING → REJECTED`; code không cho đổi tiếp trạng thái kết thúc. | Check constraint, service transition validation, history; đã phản ánh trong V002/BookingService. |
| D-06 | Admin quản lý package/category/consultant bằng thao tác nào? Xóa hay archive? | CRUD và archive bằng `is_active`; không xóa lịch sử. | Catalog fields, FK delete policy. |
| D-07 | Nội dung package/consultant/category phải dịch VI/EN từ DB? | Có, vì catalog dự kiến Admin-managed trong giao diện song ngữ. | Các bảng `*_translations`; locale fallback. |
| D-08 | Consultant assignment là một người/package hay nhiều người? | Giữ một consultant/package như model hiện tại; controller hiện xác nhận consultant được gửi khớp với package. | FK/association table nếu sau này hỗ trợ nhiều consultant. |
| D-09 | “Popular”/`bookingCount` tính theo booking tạo, confirmed hay hoàn tất? | Tính động từ booking; chưa chốt trạng thái được tính. | Truy vấn báo cáo/index, không cần cột đếm duy trì. |
| D-10 | Báo cáo Y2/Y3 cần KPI, khoảng ngày và export nào? | Chỉ thiết kế nguồn dữ liệu chuẩn; chưa tạo bảng snapshot/report. | Views/indexes và retention. |
| D-11 | Giá tiền dùng VND cố định hay cần nhiều currency? Giá/discount thay đổi có cần giữ lịch sử? | Lưu snapshot giá tại booking item; chưa lưu payment/currency riêng. | Kiểu tiền và snapshot. |
| D-12 | Ràng buộc khung giờ tư vấn theo từng chuyên viên: chống trùng lịch theo trạng thái nào (`PENDING`+`CONFIRMED` hay chỉ `CONFIRMED`), có chặn quá giờ trong ngày và có lịch rảnh riêng theo chuyên viên không? | **Đã chốt & triển khai** (`BOOKING-SLOT-01`: `OQ-1A`, `OQ-2A`, `OQ-3B`, `OQ-4A`): `PENDING` + `CONFIRMED` giữ chỗ (`REJECTED` giải phóng); chặn khung giờ đã đạt/vượt mốc bắt đầu trong ngày (`Asia/Ho_Chi_Minh`); khóa bi quan `consultants` (`PESSIMISTIC_WRITE`) chống race condition; thêm `GET /booking/occupied-slots` + `static/js/booking-slots.js` tuân thủ CSP; lịch rảnh riêng tách sang phase sau. | Composite index `IX_booking_items_consultant_date_time(consultant_id, preferred_date, preferred_time)` trong `V008__booking_slot_index.sql`. |
| D-13 | Quyền xác nhận lịch giữa Chuyên viên và Admin, cùng cách xử lý khi giỏ hàng chứa gói của nhiều chuyên viên khác nhau? | **Đã chốt & triển khai** (`OQ-5A-1 + 5B-1`): chỉ `CONSULTANT` được `CONFIRMED` lịch của chính mình (có kiểm tra không trùng `CONFIRMED` khác); `ADMIN` giám sát & `REJECTED` (chỉ fallback `CONFIRMED` khi `account_id IS NULL`); checkout giỏ nhiều chuyên viên tự tách thành 1 booking riêng theo từng chuyên viên trong cùng transaction. | Giữ nguyên schema `bookings.status` (không cần thêm `item_status` trên `booking_items`). |

## Giả định dùng cho bản ERD

1. SQL Server tiếp tục là CSDL; không đổi database engine.
2. Public account là Student; Admin là quyền được cấp riêng.
3. Một package hiện gắn một consultant, theo `ConsultationPackage` đang có.
4. Booking header có trạng thái chung; status history là dữ liệu audit. Code hiện cho phép chuyển trạng thái đúng một lần từ `PENDING` tới một trong hai trạng thái kết thúc đã xác nhận.
5. Một cart có thể chứa nhiều package; checkout gộp thành một booking với trạng thái chung; lịch hẹn lưu riêng ở từng booking item; mỗi package xuất hiện tối đa một lần trong cart.

D-01…D-03 đã chốt trước Phase 5. D-04…D-05 đã được phản ánh trong quy tắc provisioning và chuyển trạng thái hiện có; D-06…D-11 được xem xét trước module tương ứng.
