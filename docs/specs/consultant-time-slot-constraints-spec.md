# Spec: Ràng buộc khung giờ tư vấn của chuyên viên (`BOOKING-SLOT-01`)

> **Trạng thái:** Implemented (`BOOKING-SLOT-01`) — Đã chốt `OQ-1A`, `OQ-2A`, `OQ-3B`, `OQ-4A`, `OQ-5A-1`, `OQ-5B-1` và hoàn tất triển khai kèm kiểm thử đầy đủ.
> **Quyết định liên quan:** [`docs/database-foundation/open-decisions.md`](../database-foundation/open-decisions.md) (`D-12`, `D-13`)

---

## 1. Objective

Ngăn tình trạng trùng lịch tư vấn (double-booking) cho cùng một chuyên viên trong cùng ngày và khung giờ, đồng thời xác định rõ phạm vi ràng buộc thời gian đặt lịch của sinh viên (`STUDENT`), chuyên viên (`CONSULTANT`) và quản trị viên (`ADMIN`).

### Hiện trạng đã rà soát
- **Đã có (chung toàn hệ thống):**
  - 3 khung giờ cố định `09:00–11:00`, `13:00–15:00`, `15:00–17:00` kiểm tra ở `BookingScheduleForm` (`@Pattern`) và `BookingService.validateCheckoutSelections(...)`.
  - Ngày hẹn không được ở quá khứ (`@FutureOrPresent` / `isBefore(LocalDate.now())`).
  - Index `IX_booking_items_consultant_date(consultant_id, preferred_date)` trong `V007__consultant_role_and_schedule.sql` (index thường, không unique).
- **Chưa có (theo chuyên viên, thời gian thực & quyền duyệt lịch):**
  1. **Chống trùng lịch theo chuyên viên:** Chưa kiểm tra trùng `(consultant_id, preferred_date, preferred_time)` khi đặt trực tiếp (`POST /booking/save`), khi checkout giỏ hàng nhiều item (`POST /booking/checkout` — gồm cả trùng giữa các item trong cùng 1 giỏ), và khi xác nhận lịch (`POST /admin/bookings/{id}/status`, `POST /consultant/schedule/{id}/status`).
  2. **Quyền đồng ý lịch thuộc về chuyên viên (thay vì Admin tự duyệt):** Hiện cả `ADMIN` (`/admin/bookings/{id}/status`) và `CONSULTANT` (`/consultant/schedule/{id}/status`) đều có thể tự bấm `CONFIRMED`. Admin thực tế không nắm lịch cá nhân của chuyên viên nên không nên tự xác nhận thay khi chuyên viên chưa đồng ý. Ngoài ra, với booking checkout nhiều gói thuộc nhiều chuyên viên khác nhau, `bookings.status` đang dùng chung 1 cột nên 1 chuyên viên bấm `CONFIRMED` sẽ chốt luôn phần lịch của chuyên viên còn lại.
  3. **Chặn khung giờ đã qua trong ngày hôm nay:** Đặt lịch với `preferredDate == today` vẫn chọn được khung giờ buổi sáng/đầu giờ chiều dù giờ hiện tại đã vượt quá mốc đó.
  4. **Lịch làm việc / khung giờ mở riêng của từng chuyên viên (tùy chọn mở rộng):** Hiện `dbo.consultants` chưa có cấu hình ca làm việc theo thứ hoặc ngày nghỉ riêng.

---

## 2. Assumptions (Giả định tạm thời — cần xác nhận)

1. Giữ nguyên 3 khung giờ chuẩn của hệ thống (`09:00–11:00`, `13:00–15:00`, `15:00–17:00`) cho giai đoạn đầu; chưa cho chuyên viên tự định nghĩa khung giờ tùy ý.
2. Múi giờ nghiệp vụ để đối chiếu ngày/giờ hiện tại là `Asia/Ho_Chi_Minh` (`UTC+7`), inject `java.time.Clock` vào service để unit test quyết định được thời gian cố định.
3. Mỗi chuyên viên chỉ phục vụ tối đa **1 buổi tư vấn** cho mỗi cặp `(preferred_date, preferred_time)`.
4. Các booking ở trạng thái `REJECTED` **không giữ chỗ** (khung giờ tự động được giải phóng để sinh viên khác đặt lại).
5. Ràng buộc phải được đảm bảo an toàn khi có request đồng thời (concurrency-safe) trên SQL Server và vẫn chạy được trên H2 SQL Server compatibility mode trong `@DataJpaTest`.
6. Chuyên viên phụ trách là người quyết định đồng ý (`CONFIRMED`) lịch tư vấn của mình vì chỉ chuyên viên biết chính xác độ rảnh thực tế; Admin chỉ giám sát, hỗ trợ hủy/từ chối (`REJECTED`) khi cần, hoặc duyệt thay trong trường hợp chuyên viên chưa được liên kết tài khoản (`consultants.account_id IS NULL`) tùy theo chốt ở `OQ-5`.

---

## 3. Proposed Requirements (Phạm vi đề xuất)

### Mức 1 — Cốt lõi (Đề xuất ưu tiên triển khai trước)
1. **Chống trùng lịch khi đặt trực tiếp (`/booking/save`):**
   - Trước khi tạo booking, kiểm tra chuyên viên có đang bận ở `(consultant_id, preferred_date, preferred_time)` bởi booking khác hay không (trạng thái giữ chỗ theo `OQ-1`).
   - Nếu trùng, giữ nguyên form và trả lỗi validation song ngữ VI/EN tại trường `preferredTime`.
2. **Chống trùng lịch khi checkout giỏ hàng (`/booking/checkout`):**
   - Kiểm tra **nội bộ giỏ hàng**: nếu 2 gói trong cùng giỏ cùng 1 chuyên viên bị chọn trùng `(preferred_date, preferred_time)`, trả lỗi validation ngay trên từng item tương ứng (không redirect mất dữ liệu người dùng vừa nhập).
   - Kiểm tra **với CSDL**: nếu bất kỳ item nào trùng lịch hiện có của chuyên viên, trả lỗi validation ngay trên item đó và không chuyển trạng thái giỏ sang `CONVERTED`.
3. **Quyền xác nhận lịch thuộc chuyên viên & chống trùng khi duyệt (`CONFIRMED`):**
   - **Phân tách quyền giữa `CONSULTANT` và `ADMIN`:**
     - `CONSULTANT` duyệt `CONFIRMED` / `REJECTED` cho các lịch được phân công của chính mình tại `/consultant/schedule`.
     - `ADMIN` tại `/admin/bookings` chỉ theo dõi danh sách/lịch sử và có thể `REJECTED` (hủy do sự cố/vi phạm kèm ghi chú), **không tự bấm `CONFIRMED`** khi chuyên viên đã có tài khoản liên kết (`account_id != null`); trường hợp chuyên viên chưa có tài khoản (`account_id == null`) xử lý theo lựa chọn ở `OQ-5`.
   - **Xử lý booking có nhiều chuyên viên khác nhau (từ giỏ hàng):** Không để chuyên viên A xác nhận hộ buổi của chuyên viên B (chốt giữa tách booking theo từng chuyên viên khi checkout hoặc lưu trạng thái duyệt riêng trên từng `booking_item` ở `OQ-5`).
   - **Kiểm tra xung đột khi xác nhận:** Tại `BookingService.updateStatusForConsultant(...)` (và nhánh fallback nếu có), kiểm tra chuyên viên chưa có booking `CONFIRMED` nào khác chiếm cùng `(consultant_id, preferred_date, preferred_time)` trong cùng transaction đã khóa bản ghi chuyên viên.
4. **Chặn khung giờ đã qua trong ngày hôm nay (tùy chọn chốt ở `OQ-2`):**
   - Khi `preferredDate == LocalDate.now(clock)`, chỉ cho phép các khung giờ chưa qua giờ bắt đầu (hoặc giờ kết thúc — cần chốt ở `OQ-2`).
5. **Hiển thị trực quan các khung giờ đã kín trên form đặt lịch / checkout (tùy chọn chốt ở `OQ-3`):**
   - Đánh dấu khung giờ bận hoặc hiển thị thông báo rõ khi người dùng chọn ngày/chuyên viên (tuân thủ CSP: không dùng inline `<script>` / `style=`).

### Mức 2 — Mở rộng (Tách pha sau nếu cần — chốt ở `OQ-4`)
- Bảng cấu hình lịch rảnh theo tuần / ngày nghỉ của từng chuyên viên (`consultant_availability` / `consultant_time_off`) và giao diện quản lý tại `/consultant/schedule` hoặc `/admin/catalog/consultants`.

---

## 4. Tech Stack

- **Runtime & Framework:** Java 17 target, Spring Boot `4.2.0`, Spring Data JPA, Spring Security, Thymeleaf, Jakarta Validation, Lombok.
- **Database:** Microsoft SQL Server (production/local Docker) + H2 SQL Server compatibility mode (`@DataJpaTest`).
- **Frontend:** Thymeleaf SSR + Bootstrap `5.3.9` + `src/main/resources/static/css/site.css` (strict CSP).
- **Dependencies mới:** Không thêm dependency Maven nào.

---

## 5. Commands

```bash
# Biên dịch kiểm tra nhanh
./mvnw -DskipTests compile

# Chạy focused tests cho booking & repository (TDD loop)
./mvnw -o test -Dtest=JpaRepositoriesTest,BookingServiceTest,BookingControllerTest,AdminBookingControllerTest,ConsultantScheduleControllerTest

# Chạy toàn bộ test suite + báo cáo coverage JaCoCo
./mvnw -B test -Pcoverage jacoco:report

# Kiểm tra đối chiếu khóa i18n VI/EN 100%
diff -u <(grep -E '^[a-zA-Z0-9_.-]+=' src/main/resources/messages.properties | cut -d= -f1 | sort) <(grep -E '^[a-zA-Z0-9_.-]+=' src/main/resources/messages_en.properties | cut -d= -f1 | sort)
```

---

## 6. Project Structure (Dự kiến tác động)

```text
database/migrations/
  V008__booking_slot_constraints.sql               # (Chỉ tạo sau khi duyệt schema) Index/constraint tối ưu tra cứu & chống trùng lịch
src/main/java/poly/asmjav203/
  model/BookingScheduleForm.java                   # Chuẩn hóa enum/metadata khung giờ (giờ bắt đầu/kết thúc)
  repository/BookingItemRepository.java            # Truy vấn kiểm tra xung đột theo (consultant_id, preferred_date, preferred_time, status)
  repository/ConsultantRepository.java             # (Nếu khóa theo consultant) Lock row chuyên viên trong transaction
  service/BookingService.java                      # Kiểm tra xung đột khi create / createFromCart / confirm + xử lý Clock
  controller/BookingController.java                # Bind lỗi xung đột về form đặt lịch & checkout không làm mất dữ liệu nhập
  controller/AdminBookingController.java           # Thông báo lỗi khi xác nhận lịch bị trùng
  controller/ConsultantScheduleController.java     # Thông báo lỗi khi chuyên viên xác nhận lịch bị trùng
src/main/resources/
  messages.properties                              # Thông báo lỗi VI
  messages_en.properties                           # Thông báo lỗi EN
  templates/booking/form.html                      # Hiển thị lỗi/trạng thái khung giờ (CSP-compliant)
  templates/booking/checkout.html                  # Hiển thị lỗi xung đột trên từng item
src/test/java/poly/asmjav203/
  repository/JpaRepositoriesTest.java              # Test truy vấn kiểm tra xung đột trên H2
  service/BookingServiceTest.java                  # Test unit xung đột đơn, giỏ hàng, confirm, và quá giờ trong ngày
  controller/BookingControllerTest.java            # Test MockMvc trả lỗi validation trên form/checkout
  controller/AdminBookingControllerTest.java       # Test MockMvc lỗi xung đột khi admin confirm
  controller/ConsultantScheduleControllerTest.java # Test MockMvc lỗi xung đột khi consultant confirm
```

---

## 7. Code Style

- Constructor injection, `@Transactional` cho thao tác ghi, `@Transactional(readOnly = true)` cho thao tác đọc (`open-in-view=false`).
- Giữ chuẩn đặt tên ngoại lệ domain rõ ràng hoặc kết quả có cấu trúc để controller gắn đúng lỗi vào `BindingResult` (ví dụ `bindingResult.rejectValue("preferredTime", ...)` / `items[i].preferredTime`) thay vì nuốt lỗi chung chung.
- Ví dụ quy ước kiểm tra trong `BookingService`:

```java
// Kiểm tra xung đột khung giờ trong cùng transaction sau khi khóa bản ghi consultant
boolean occupied = bookingItemRepository.existsOccupiedSlot(
        consultantId, preferredDate, preferredTime, BLOCKING_STATUSES);
if (occupied) {
    throw new BookingSlotConflictException(consultantId, preferredDate, preferredTime);
}
```

- Strict CSP trong Thymeleaf: tuyệt đối không thêm inline `<script>` hoặc thuộc tính `style=`.

---

## 8. Testing Strategy (TDD)

1. **Repository Slice (`@DataJpaTest` — `JpaRepositoriesTest`):**
   - Kiểm tra truy vấn tìm xung đột với `PENDING`, `CONFIRMED`, và xác nhận `REJECTED` không chặn đặt lại.
   - Kiểm tra cùng ngày khác khung giờ hoặc cùng khung giờ khác chuyên viên đều hợp lệ.
2. **Service Unit (`BookingServiceTest`):**
   - `create(...)`: chặn khi trùng khung giờ; cho phép khi khung giờ trước đó đã `REJECTED`.
   - `createFromCart(...)`: chặn khi 2 item trong cùng giỏ trùng `(consultantId, date, time)`; chặn khi 1 item trùng với DB (giỏ giữ nguyên `ACTIVE`, không `CONVERTED`).
   - `updateStatus(...)` / `updateStatusForConsultant(...)`: chặn `CONFIRMED` khi trùng lịch (nếu áp dụng chính sách chỉ `CONFIRMED` giữ chỗ).
   - Quá giờ trong ngày hôm nay: test bằng `Clock.fixed(...)` tại ranh giới trước/sau giờ bắt đầu từng slot.
3. **WebMvc (`BookingControllerTest`, `AdminBookingControllerTest`, `ConsultantScheduleControllerTest`):**
   - Xác nhận khi xung đột, form trả về trang hiện tại kèm lỗi validation song ngữ và giữ lại input của người dùng.

---

## 9. Boundaries

- **Always:**
  - Chạy focused tests + full suite trước khi hoàn tất; giữ 100% parity khóa `messages.properties` và `messages_en.properties`.
  - Mọi kiểm tra khung giờ phải thực thi ở **server-side** (không chỉ ẩn option trên UI).
  - Bảo đảm CSRF và strict CSP trên mọi template thay đổi.
- **Ask first:**
  - Bất kỳ thay đổi DDL/migration mới (`V008__...sql`) hoặc bảng cấu hình lịch rảnh chuyên viên.
  - Thay đổi hành vi tự động hủy/từ chối các booking `PENDING` khác khi 1 booking được `CONFIRMED`.
- **Never:**
  - Sửa trực tiếp các file migration lịch sử (`V002`–`V007`).
  - Xóa hoặc bỏ qua test đang fail.
  - Dùng inline `<script>`/`style=` trong template.

---

## 10. Success Criteria

- Không thể tạo hoặc xác nhận 2 booking cùng chiếm `(consultant_id, preferred_date, preferred_time)` trái với chính sách giữ chỗ đã chốt ở `OQ-1`.
- Quản trị viên không thể tự ý `CONFIRMED` lịch tư vấn thay cho chuyên viên đang có tài khoản hoạt động (`OQ-5`); chuyên viên không thể vô tình xác nhận hộ buổi tư vấn thuộc chuyên viên khác.
- Checkout nhiều gói trong giỏ hàng phát hiện được cả xung đột nội bộ giữa các gói lẫn xung đột với dữ liệu DB, báo lỗi đúng item và không làm mất giỏ hàng.
- Booking ở trạng thái `REJECTED` giải phóng khung giờ ngay lập tức cho lượt đặt mới.
- Nếu bật chặn quá giờ trong ngày (`OQ-2`), mọi khung giờ đã quá mốc cấu hình bị từ chối ở server-side.
- Toàn bộ unit/repository/controller tests pass, khóa VI/EN khớp 100%, tuân thủ CSP.

---

## 11. Open Questions (Đã chốt)

| ID | Câu hỏi | Quyết định đã chốt |
|---|---|---|
| **OQ-1** | Trạng thái nào giữ chỗ khung giờ của chuyên viên? | **A (Đã chốt):** `PENDING` + `CONFIRMED` giữ chỗ ngay lúc đặt; `REJECTED` giải phóng khung giờ. |
| **OQ-2** | Chặn đặt khung giờ đã qua trong ngày hôm nay? | **A (Đã chốt):** Chặn khi giờ hiện tại (`Asia/Ho_Chi_Minh`, `UTC+7`) đã đạt hoặc vượt mốc **bắt đầu** của khung giờ. |
| **OQ-3** | Hiển thị/disable trực quan khung giờ đã kín trên UI? | **B (Đã chốt):** Bổ sung `GET /booking/occupied-slots` (yêu cầu `ROLE_STUDENT`) + file JS ngoài `static/js/booking-slots.js` tuân thủ CSP; server-side validation vẫn là lớp chốt cuối. |
| **OQ-4** | Lịch làm việc / ngày nghỉ riêng từng chuyên viên? | **A (Đã chốt):** Tách sang phase sau; đợt này chỉ thêm migration additive `V008__booking_slot_index.sql`. |
| **OQ-5** | Quyền duyệt lịch Chuyên viên vs Admin & giỏ nhiều chuyên viên? | **5A-1 + 5B-1 (Đã chốt):** Chỉ `CONSULTANT` được `CONFIRMED` lịch của mình; `ADMIN` giám sát & `REJECTED` (chỉ fallback `CONFIRMED` khi `account_id IS NULL`). Checkout nhiều chuyên viên tự tách 1 booking riêng cho từng chuyên viên trong cùng transaction. |
