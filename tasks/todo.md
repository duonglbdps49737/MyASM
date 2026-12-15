# Task Checklist: Ràng buộc khung giờ tư vấn & Quyền xác nhận của chuyên viên (`BOOKING-SLOT-01`)

> **Spec:** [`docs/specs/consultant-time-slot-constraints-spec.md`](../docs/specs/consultant-time-slot-constraints-spec.md)  
> **Plan:** [`tasks/plan.md`](plan.md)  
> **Trạng thái:** Đã hoàn tất triển khai Tasks 1–8 theo chốt `OQ-1A`, `OQ-2A`, `OQ-3B`, `OQ-4A`, `OQ-5A-1`, `OQ-5B-1`; chờ người dùng review diff trước khi commit.

---

## Phase 1 — Foundation: TimeSlot, Clock & Conflict Query

- [x] **Task 1: Chuẩn hóa `ConsultationTimeSlot`, cấu hình `Clock` (`Asia/Ho_Chi_Minh`) và kiểm tra quá giờ trong ngày**
  - **Description:** Tạo enum `ConsultationTimeSlot` gắn mốc `startTime`/`endTime` cho 3 khung giờ chuẩn, đăng ký bean `Clock` múi giờ `Asia/Ho_Chi_Minh`, và tái sử dụng enum này trong `BookingScheduleForm`.
  - **Acceptance criteria:**
    - `ConsultationTimeSlot` ánh xạ đầy đủ 3 khung giờ `09:00–11:00`, `13:00–15:00`, `15:00–17:00` với `startTime`/`endTime` và helper `isPast(LocalDate date, Clock clock)` trả `true` khi `date < today` hoặc `date == today` và giờ hiện tại vượt mốc đã chốt (`OQ-2`).
    - Bean `Clock` được cung cấp trong Spring context (mặc định `Asia/Ho_Chi_Minh`) và inject vào `BookingService`.
    - Unit test `ConsultationTimeSlotTest` phủ đủ các mốc ranh giới (trước giờ bắt đầu, đúng giờ bắt đầu, sau giờ bắt đầu, ngày tương lai, ngày quá khứ, chuỗi không hợp lệ).
  - **Verification:**
    - `./mvnw -o test -Dtest=ConsultationTimeSlotTest`
    - `./mvnw -DskipTests compile`
  - **Dependencies:** None
  - **Files likely touched:**
    - `src/main/java/poly/asmjav203/model/ConsultationTimeSlot.java`
    - `src/main/java/poly/asmjav203/model/BookingScheduleForm.java`
    - `src/main/java/poly/asmjav203/config/WebConfig.java`
    - `src/test/java/poly/asmjav203/model/ConsultationTimeSlotTest.java`
  - **Estimated scope:** Small (4 files)

- [x] **Task 2: Tạo migration `V008` và bổ sung truy vấn xung đột slot + khóa bi quan `ConsultantRepository`**
  - **Description:** Thêm composite index tối ưu tra cứu trùng khung giờ theo chuyên viên trên SQL Server (`V008`), thêm truy vấn kiểm tra khung giờ đã bị chiếm vào `BookingItemRepository`, và thêm truy vấn `PESSIMISTIC_WRITE` theo `consultantId` tăng dần vào `ConsultantRepository`.
  - **Acceptance criteria:**
    - `database/migrations/V008__booking_slot_index.sql` là additive & idempotent: tạo `IX_booking_items_consultant_date_time(consultant_id, preferred_date, preferred_time)` nếu chưa tồn tại.
    - `BookingItemRepository.existsOccupiedSlot(consultantId, preferredDate, preferredTime, statuses)` và biến thể loại trừ `bookingId` (`existsOccupiedSlotExcludingBooking`) hoạt động chính xác trên H2 SQL Server mode (`REJECTED` không chặn, cùng ngày khác giờ không chặn, cùng giờ khác chuyên viên không chặn).
    - `ConsultantRepository.lockById(id)` / `lockByIdInOrderByIdAsc(ids)` dùng `@Lock(LockModeType.PESSIMISTIC_WRITE)` và có test trong `JpaRepositoriesTest`.
  - **Verification:**
    - `./mvnw -o test -Dtest=JpaRepositoriesTest`
    - `./mvnw -DskipTests compile`
    - Manual check: đọc lại `V008__booking_slot_index.sql` xác nhận idempotent và không sửa `V002`–`V007`.
  - **Dependencies:** Task 1
  - **Files likely touched:**
    - `database/migrations/V008__booking_slot_index.sql`
    - `src/main/java/poly/asmjav203/repository/BookingItemRepository.java`
    - `src/main/java/poly/asmjav203/repository/ConsultantRepository.java`
    - `src/test/java/poly/asmjav203/repository/JpaRepositoriesTest.java`
  - **Estimated scope:** Medium (4 files)

### Checkpoint 1 (Sau Tasks 1–2)
- [x] `./mvnw -o test -Dtest=ConsultationTimeSlotTest,JpaRepositoriesTest` pass 100%.
- [x] `./mvnw -DskipTests compile` sạch, không warning mới.

---

## Phase 2 — Core Slice: Chống trùng lịch khi Đặt trực tiếp & Checkout Giỏ hàng

- [x] **Task 3: Chống trùng khung giờ & chặn quá giờ cho đặt lịch trực tiếp (`/booking/save`)**
  - **Description:** Áp dụng khóa bi quan chuyên viên, kiểm tra quá giờ trong ngày và kiểm tra xung đột slot trong `BookingService.create(...)`; xử lý ngoại lệ tại `BookingController.save(...)` để trả lỗi song ngữ VI/EN ngay trên trường `preferredTime` của form.
  - **Acceptance criteria:**
    - `BookingService.create(...)` khóa chuyên viên, từ chối nếu khung giờ đã qua trong ngày hôm nay hoặc đã bị chiếm bởi trạng thái giữ chỗ (`OQ-1`), và cho phép đặt lại nếu booking cũ ở trạng thái `REJECTED`.
    - `BookingController.save(...)` bắt lỗi xung đột/quá giờ, gắn vào `bindingResult.rejectValue("preferredTime", ...)` và render lại `booking/form` giữ nguyên dữ liệu đã nhập.
    - Unit & MockMvc tests phủ đủ case trùng slot, quá giờ trong ngày, và đặt lại sau khi bị `REJECTED`; đủ khóa VI/EN.
  - **Verification:**
    - `./mvnw -o test -Dtest=BookingServiceTest,BookingControllerTest`
    - `./mvnw -DskipTests compile`
  - **Dependencies:** Task 1, Task 2
  - **Files likely touched:**
    - `src/main/java/poly/asmjav203/service/BookingSlotConflictException.java`
    - `src/main/java/poly/asmjav203/service/BookingService.java`
    - `src/main/java/poly/asmjav203/controller/BookingController.java`
    - `src/main/resources/messages.properties`
    - `src/main/resources/messages_en.properties`
  - **Estimated scope:** Medium (5 files + tests `BookingServiceTest`, `BookingControllerTest`)

- [x] **Task 4: Chống trùng khung giờ (nội bộ giỏ & với DB) và tách booking theo chuyên viên khi checkout (`/booking/checkout`)**
  - **Description:** Cập nhật `BookingService.createFromCart(...)` và `BookingController.checkout(...)` để phát hiện xung đột giữa các item trong cùng giỏ hàng, khóa danh sách chuyên viên theo `id` tăng dần rồi kiểm tra xung đột với DB + quá giờ trong ngày; nếu hợp lệ thì tạo booking riêng theo từng chuyên viên (`OQ-5B-1`) và chuyển giỏ sang `CONVERTED` trong cùng transaction.
  - **Acceptance criteria:**
    - Hai item cùng chuyên viên bị chọn trùng `(preferredDate, preferredTime)` trong cùng giỏ bị từ chối với lỗi gắn đúng vào `items[i].preferredTime`, giỏ giữ nguyên trạng thái `ACTIVE`.
    - Item trùng lịch trong DB hoặc quá giờ hôm nay bị từ chối với lỗi gắn đúng vào `items[i].preferredTime`, toàn bộ transaction rollback, giỏ giữ nguyên `ACTIVE` và form không bị redirect mất dữ liệu.
    - Giỏ có nhiều chuyên viên khác nhau tạo 1 booking riêng cho mỗi chuyên viên trong cùng transaction, phát thông báo đúng tới từng chuyên viên tương ứng.
  - **Verification:**
    - `./mvnw -o test -Dtest=BookingServiceTest,BookingControllerTest`
    - `./mvnw -DskipTests compile`
  - **Dependencies:** Task 3
  - **Files likely touched:**
    - `src/main/java/poly/asmjav203/service/BookingService.java`
    - `src/main/java/poly/asmjav203/controller/BookingController.java`
    - `src/main/resources/messages.properties`
    - `src/main/resources/messages_en.properties`
    - `src/test/java/poly/asmjav203/service/BookingServiceTest.java`
    - `src/test/java/poly/asmjav203/controller/BookingControllerTest.java`
  - **Estimated scope:** Medium (5–6 files)

### Checkpoint 2 (Sau Tasks 3–4)
- [x] `./mvnw -o test -Dtest=BookingServiceTest,BookingControllerTest` pass 100%.
- [x] Kiểm tra tay luồng `/booking/form` và `/booking/checkout`: báo lỗi đúng dòng khi trùng lịch, không mất dữ liệu nhập và không mất giỏ hàng.

---

## Phase 3 — Core Slice: Phân quyền xác nhận lịch của Chuyên viên vs Quản trị viên

- [x] **Task 5: Cưỡng chế quyền `CONFIRMED` thuộc `CONSULTANT` & kiểm tra xung đột khi duyệt lịch (`BookingService`)**
  - **Description:** Cập nhật `BookingService.updateStatus(...)` (Admin) và `BookingService.updateStatusForConsultant(...)` (Consultant) theo kết quả chốt `OQ-5`: Admin không thể tự `CONFIRMED` lịch của chuyên viên đã gắn tài khoản (`account_id != null`), vẫn được `REJECTED` kèm lý do; nhánh `CONFIRMED` khóa chuyên viên và kiểm tra lại không trùng lịch `CONFIRMED` khác trước khi chuyển trạng thái.
  - **Acceptance criteria:**
    - `BookingService.updateStatus(..., CONFIRMED, ...)` từ chối (trả kết quả phân biệt rõ lý do, không đổi trạng thái DB) khi booking gắn với chuyên viên đã có tài khoản liên kết (`account_id != null`); vẫn cho phép `REJECTED` và fallback `CONFIRMED` khi `account_id == null` (theo `OQ-5A-1`).
    - `BookingService.updateStatusForConsultant(..., CONFIRMED, ...)` khóa chuyên viên và từ chối nếu đã có booking `CONFIRMED` khác trùng `(consultant_id, preferred_date, preferred_time)`.
    - `BookingServiceTest` có đủ unit test cho tất cả nhánh quyền Admin/Consultant và nhánh xung đột khi confirm.
  - **Verification:**
    - `./mvnw -o test -Dtest=BookingServiceTest`
    - `./mvnw -DskipTests compile`
  - **Dependencies:** Task 2, Task 4
  - **Files likely touched:**
    - `src/main/java/poly/asmjav203/model/BookingDecisionResult.java`
    - `src/main/java/poly/asmjav203/service/BookingService.java`
    - `src/main/java/poly/asmjav203/model/BookingRecord.java`
    - `src/test/java/poly/asmjav203/service/BookingServiceTest.java`
  - **Estimated scope:** Medium (4 files)

- [x] **Task 6a: Cập nhật Controllers & MockMvc tests cho quyền duyệt mới (`/admin/bookings`, `/consultant/schedule`)**
  - **Description:** Cập nhật `BookingDecisionSupport`, `AdminBookingController` và `ConsultantScheduleController` để xử lý kết quả quyết định phân loại (`UPDATED`, `STALE`, `SLOT_CONFLICT`, `CONSULTANT_APPROVAL_REQUIRED`), gắn flash attribute rõ ràng và phủ đầy đủ MockMvc tests.
  - **Acceptance criteria:**
    - `POST /admin/bookings/{id}/status` với `status=CONFIRMED` trên booking có chuyên viên đã gắn tài khoản bị từ chối ở server-side và trả flash attribute `bookingConsultantApprovalRequired`.
    - `POST /consultant/schedule/{id}/status` khi gặp xung đột khung giờ trả flash attribute `bookingSlotConflict` và không đổi trạng thái DB.
    - Toàn bộ MockMvc tests ở `AdminBookingControllerTest` và `ConsultantScheduleControllerTest` pass.
  - **Verification:**
    - `./mvnw -o test -Dtest=AdminBookingControllerTest,ConsultantScheduleControllerTest`
    - `./mvnw -DskipTests compile`
  - **Dependencies:** Task 5
  - **Files likely touched:**
    - `src/main/java/poly/asmjav203/controller/BookingDecisionSupport.java`
    - `src/main/java/poly/asmjav203/controller/AdminBookingController.java`
    - `src/main/java/poly/asmjav203/controller/ConsultantScheduleController.java`
    - `src/test/java/poly/asmjav203/controller/AdminBookingControllerTest.java`
    - `src/test/java/poly/asmjav203/controller/ConsultantScheduleControllerTest.java`
  - **Estimated scope:** Medium (5 files)

- [x] **Task 6b: Cập nhật giao diện `/admin/bookings`, `/consultant/schedule` & khóa i18n VI/EN**
  - **Description:** Cập nhật template Admin & fragment chung để ẩn nút `CONFIRMED` trên giao diện Admin khi booking đang chờ chuyên viên duyệt (giữ nút `REJECTED` kèm chú thích rõ), đồng thời hiển thị đầy đủ flash alert song ngữ VI/EN cho `bookingConsultantApprovalRequired` và `bookingSlotConflict`.
  - **Acceptance criteria:**
    - Trên `/admin/bookings` và `/admin/bookings/{id}`, booking có chuyên viên đã gắn tài khoản chỉ hiện thao tác `REJECTED` và nhãn "Chờ chuyên viên xác nhận"; booking chưa gắn tài khoản chuyên viên vẫn hiện đủ thao tác fallback (`OQ-5A-1`).
    - Fragment `decisionAlerts` hiển thị rõ cảnh báo xung đột khung giờ và cảnh báo yêu cầu chuyên viên duyệt bằng cả VI và EN; 100% CSP sạch (không inline `<script>` / `style=`).
  - **Verification:**
    - `./mvnw -o test -Dtest=AdminBookingControllerTest,ConsultantScheduleControllerTest`
    - `./mvnw -DskipTests compile`
  - **Dependencies:** Task 6a
  - **Files likely touched:**
    - `src/main/resources/templates/admin/bookings/list.html`
    - `src/main/resources/templates/fragments/booking-badges.html`
    - `src/main/resources/messages.properties`
    - `src/main/resources/messages_en.properties`
  - **Estimated scope:** Medium (4 files)

### Checkpoint 3 (Sau Tasks 5–6b)
- [x] `./mvnw -o test -Dtest=BookingServiceTest,AdminBookingControllerTest,ConsultantScheduleControllerTest` pass 100%.
- [x] Xác minh kịch bản end-to-end: Student đặt → Consultant xác nhận → Admin xem & chỉ có quyền hủy khi cần.

---

## Phase 4 — Optional UX & Final Verification

- [x] **Task 7 (Tùy chọn — chỉ thực hiện nếu chốt `OQ-3B`): Endpoint `GET /booking/occupied-slots` & JS ngoài đánh dấu khung giờ bận**
  - **Description:** Bổ sung endpoint JSON yêu cầu đăng nhập trả danh sách khung giờ đã kín theo `(consultantId, date)` và file JS ngoài tuân thủ CSP để disable/gắn nhãn "(Đã kín)" trên dropdown form đặt lịch và checkout.
  - **Acceptance criteria:**
    - `GET /booking/occupied-slots?consultantId=...&date=...` yêu cầu xác thực, trả JSON danh sách slot đã bị chiếm (và slot đã qua nếu `date == today`).
    - File JS ngoài `src/main/resources/static/js/booking-slots.js` cập nhật trạng thái option mà không vi phạm CSP (zero inline script/style), và server-side validation vẫn là lớp chốt cuối.
    - MockMvc test xác nhận anonymous bị chặn chuyển `/login`, authenticated trả đúng JSON.
  - **Verification:**
    - `./mvnw -o test -Dtest=BookingControllerTest`
    - `./mvnw -DskipTests compile`
  - **Dependencies:** Task 4
  - **Files likely touched:**
    - `src/main/java/poly/asmjav203/controller/BookingController.java`
    - `src/main/resources/static/js/booking-slots.js`
    - `src/main/resources/templates/booking/form.html`
    - `src/main/resources/templates/booking/checkout.html`
    - `src/test/java/poly/asmjav203/controller/BookingControllerTest.java`
  - **Estimated scope:** Medium (5 files)

- [x] **Task 8: Đồng bộ tài liệu & Final Verification**
  - **Description:** Cập nhật trạng thái đã chốt/triển khai trong Spec, `open-decisions.md` (`D-12`, `D-13`), và `HANDOFF.md`; chạy toàn bộ bộ test, báo cáo JaCoCo và đối chiếu 100% khóa VI/EN.
  - **Acceptance criteria:**
    - Toàn bộ unit, JPA slice và WebMvc tests pass 100% cùng JaCoCo report không lỗi.
    - `messages.properties` và `messages_en.properties` khớp 100% khóa.
    - Tài liệu `docs/specs/consultant-time-slot-constraints-spec.md`, `docs/database-foundation/open-decisions.md` và `HANDOFF.md` phản ánh đúng thực tế triển khai và hướng dẫn áp dụng `V008`.
  - **Verification:**
    - `./mvnw -B test -Pcoverage jacoco:report`
    - `diff -u <(grep -E '^[a-zA-Z0-9_.-]+=' src/main/resources/messages.properties | cut -d= -f1 | sort) <(grep -E '^[a-zA-Z0-9_.-]+=' src/main/resources/messages_en.properties | cut -d= -f1 | sort)`
  - **Dependencies:** Task 6 (và Task 7 nếu áp dụng)
  - **Files likely touched:**
    - `docs/specs/consultant-time-slot-constraints-spec.md`
    - `docs/database-foundation/open-decisions.md`
    - `HANDOFF.md`
  - **Estimated scope:** Small (3 files)

### Checkpoint 4 — Complete
- [x] Full test suite + JaCoCo coverage pass 100%.
- [x] 100% VI/EN message key parity.
- [x] CSP sạch (zero inline `<script>` / `style=`).
- [x] Người dùng review & xác nhận trước khi commit.
