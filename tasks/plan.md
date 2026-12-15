# Implementation Plan: Ràng buộc khung giờ tư vấn & Quyền xác nhận của chuyên viên (`BOOKING-SLOT-01`)

> **Spec tham chiếu:** [`docs/specs/consultant-time-slot-constraints-spec.md`](../docs/specs/consultant-time-slot-constraints-spec.md)  
> **Task checklist:** [`tasks/todo.md`](todo.md)  
> **Quyết định liên quan:** [`docs/database-foundation/open-decisions.md`](../docs/database-foundation/open-decisions.md) (`D-12`, `D-13`)

---

## Overview

Triển khai ràng buộc khung giờ tư vấn theo từng chuyên viên và siết lại luồng duyệt lịch đúng vai trò nghiệp vụ cho CareerPath Booking Portal:
1. Chặn đặt trùng khung giờ `(consultant_id, preferred_date, preferred_time)` cho cả đặt trực tiếp (`/booking/save`) lẫn checkout giỏ hàng (`/booking/checkout`) một cách an toàn khi đồng thời.
2. Chặn đặt các khung giờ đã qua mốc bắt đầu trong ngày hôm nay theo múi giờ `Asia/Ho_Chi_Minh`.
3. Phân tách đúng quyền duyệt: **chỉ Chuyên viên (`CONSULTANT`) được `CONFIRMED` lịch của chính mình**; Quản trị viên (`ADMIN`) giám sát và chỉ được `REJECTED` (hủy sự cố) hoặc duyệt thay trong trường hợp chuyên viên chưa liên kết tài khoản (`account_id IS NULL`), đồng thời tránh tình trạng 1 chuyên viên xác nhận hộ lịch của chuyên viên khác khi sinh viên checkout nhiều gói từ giỏ hàng.

*(Ghi chú: Các phase trước — Admin Portal, Cart & Checkout, Admin Reports, Account Profile — đã hoàn thành và lưu lịch sử trong Git cũng như `docs/specs/`.)*

---

## Architecture Decisions

1. **Chuẩn hóa khung giờ bằng enum `ConsultationTimeSlot` + inject `Clock` (`Asia/Ho_Chi_Minh`):**
   - Thay vì lặp chuỗi cố định `"09:00–11:00|13:00–15:00|15:00–17:00"` rải rác, tạo enum gắn `label`, `startTime`, `endTime` để kiểm tra hợp lệ và kiểm tra quá giờ trong ngày nhất quán.
   - Đăng ký bean `Clock` (mặc định `ZoneId.of("Asia/Ho_Chi_Minh")`) giúp unit test kiểm soát chính xác ranh giới thời gian bằng `Clock.fixed(...)`.
2. **Chống race condition bằng khóa bi quan trên `consultants` (`PESSIMISTIC_WRITE`) + kiểm tra trong cùng `@Transactional`:**
   - Trước khi kiểm tra trùng slot và lưu `bookings` / `booking_items` (hoặc xác nhận `CONFIRMED`), khóa bản ghi `ConsultantEntity` theo thứ tự `consultantId` tăng dần để triệt tiêu deadlock khi checkout nhiều chuyên viên.
   - Chạy đồng nhất trên cả SQL Server (production/Docker) và H2 SQL Server compatibility mode (`@DataJpaTest`), tránh phụ thuộc vào filtered unique index đặc thù không chạy được trên H2 hoặc không join được cột `bookings.status`.
3. **Migration additive & idempotent `V008__booking_slot_index.sql`:**
   - Thêm composite index `IX_booking_items_consultant_date_time(consultant_id, preferred_date, preferred_time)` hỗ trợ truy vấn kiểm tra trùng slot nhanh. Không sửa các file migration lịch sử `V002`–`V007`.
4. **Ngoại lệ domain có cấu trúc để giữ dữ liệu form khi lỗi xung đột:**
   - Tạo ngoại lệ domain (ví dụ `BookingSlotConflictException` / `BookingPastTimeSlotException` mang chỉ số item hoặc field) để `BookingController` gắn lỗi trực tiếp vào `BindingResult` (`preferredTime` hoặc `items[i].preferredTime`) thay vì redirect về `/cart` làm mất dữ liệu người dùng vừa nhập.
5. **Quyền duyệt lịch theo đúng vai trò chuyên viên (mặc định theo đề xuất `OQ-5A-1 + 5B-1`):**
   - `BookingService.updateStatus(...)` (nhánh `ADMIN`): từ chối `CONFIRMED` nếu booking thuộc chuyên viên đã có tài khoản liên kết (`account_id != null`); vẫn cho phép `REJECTED` (hủy khẩn cấp kèm ghi chú) và chỉ fallback `CONFIRMED` khi chuyên viên chưa liên kết tài khoản (`account_id == null`).
   - `BookingService.createFromCart(...)`: nhóm các item trong giỏ theo `consultantId` để tạo **1 booking riêng cho từng chuyên viên** trong cùng 1 transaction (sau khi đã validate toàn bộ giỏ & khóa các chuyên viên theo thứ tự `id` tăng dần). Nhờ vậy mỗi chuyên viên chỉ thấy và duyệt đúng lịch của mình, không ảnh hưởng chuyên viên khác, giữ nguyên cấu trúc bảng `bookings`/`booking_items` đơn giản. *(Nếu người dùng chọn `5B-2` duyệt ở mức `booking_item`, Task 5 sẽ chuyển sang bổ sung cột `item_status` trong `V008`.)*

---

## Dependency Graph & Execution Order

```text
[Task 1: ConsultationTimeSlot + Clock bean + past-slot check]
        │
        ▼
[Task 2: V008 index migration + BookingItemRepository conflict query + ConsultantRepository lock]
        │
        ├──► [Task 3: Single booking conflict & past-slot validation (/booking/save)]
        │
        ├──► [Task 4: Cart checkout conflict (intra-cart & DB) + consultant-grouped bookings (/booking/checkout)]
        │
        └──► [Task 5: Consultant-only CONFIRMED guard & conflict check on confirm (Service)]
                    │
                    ▼
             [Task 6: Admin & Consultant UI updates + i18n/CSP (/admin/bookings, /consultant/schedule)]
                    │
                    ▼
             [Task 7 (Optional per OQ-3B): Occupied-slots endpoint & CSP-safe dropdown hints]
                    │
                    ▼
             [Task 8: Docs sync + Full test suite + JaCoCo + i18n parity verification]
```

- **Tuần tự bắt buộc:** Task 1 → Task 2 → (Tasks 3, 4, 5) → Task 6 → (Task 7 tùy chọn) → Task 8.
- **Có thể song song sau Checkpoint 1:** Task 3 (Single booking), Task 4 (Cart checkout) và Task 5 (Approval authority) tác động chủ yếu vào các nhánh độc lập trong `BookingService` và controller riêng (nhưng nên làm tuần tự trên cùng 1 nhánh để giữ diff gọn và test sạch sau mỗi task).

---

## Phases & Checkpoints

### Phase 1: Foundation — TimeSlot, Clock & Conflict Query
- [x] **Task 1:** Chuẩn hóa `ConsultationTimeSlot`, cấu hình `Clock` (`Asia/Ho_Chi_Minh`) và kiểm tra khung giờ đã qua trong ngày.
- [x] **Task 2:** Tạo `V008__booking_slot_index.sql`, bổ sung truy vấn xung đột slot trong `BookingItemRepository` và khóa bi quan trong `ConsultantRepository`.

#### Checkpoint 1 (Sau Tasks 1–2)
- `./mvnw -o test -Dtest=ConsultationTimeSlotTest,JpaRepositoriesTest` pass 100%.
- `./mvnw -DskipTests compile` sạch.

### Phase 2: Core Slice — Chống trùng khung giờ khi Đặt lịch & Checkout
- [x] **Task 3:** Bổ sung chống trùng lịch & chặn quá giờ cho đặt lịch trực tiếp (`BookingService.create` + `BookingController.save` + i18n VI/EN).
- [x] **Task 4:** Bổ sung chống trùng lịch (nội bộ giỏ & với DB), chặn quá giờ và tách booking theo chuyên viên khi checkout giỏ hàng (`BookingService.createFromCart` + `BookingController.checkout` + i18n VI/EN).

#### Checkpoint 2 (Sau Tasks 3–4)
- `./mvnw -o test -Dtest=BookingServiceTest,BookingControllerTest` pass 100%.
- Kiểm tra form `/booking/form` và `/booking/checkout` giữ nguyên input và giỏ `ACTIVE` khi phát sinh lỗi xung đột.

### Phase 3: Core Slice — Quyền xác nhận lịch của Chuyên viên vs Quản trị viên
- [x] **Task 5:** Cưỡng chế quyền `CONFIRMED` thuộc `CONSULTANT` trong `BookingService` (Admin chỉ `REJECTED` hoặc fallback khi `account_id == null`) và kiểm tra xung đột khi duyệt `CONFIRMED`.
- [x] **Task 6a:** Cập nhật `BookingDecisionSupport`, `AdminBookingController`, `ConsultantScheduleController` cùng MockMvc tests cho các nhánh quyền & xung đột.
- [x] **Task 6b:** Cập nhật giao diện `/admin/bookings` (`list.html`, `detail.html`, `booking-badges.html`) và `/consultant/schedule` theo quyền thao tác mới + i18n VI/EN (tuân thủ CSP).

#### Checkpoint 3 (Sau Tasks 5–6b)
- `./mvnw -o test -Dtest=BookingServiceTest,AdminBookingControllerTest,ConsultantScheduleControllerTest` pass 100%.

### Phase 4: Optional UX & Final Verification
- [x] **Task 7 (Đã chốt `OQ-3B`):** Endpoint `GET /booking/occupied-slots` (đã xác thực `ROLE_STUDENT`) + file JS ngoài `static/js/booking-slots.js` (tuân thủ CSP) đánh dấu khung giờ đã kín/quá giờ theo `(consultantId, date)`.
- [x] **Task 8:** Đồng bộ trạng thái Spec, `open-decisions.md` (`D-12`, `D-13`), `HANDOFF.md`; chạy toàn bộ test suite + JaCoCo + đối chiếu 100% khóa VI/EN.

#### Checkpoint 4 (Complete)
- `./mvnw -B test -Pcoverage jacoco:report` pass 100%.
- `messages.properties` và `messages_en.properties` khớp 100% khóa.
- Review toàn bộ diff với người dùng trước khi commit.

---

## Risks and Mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| Race condition: 2 sinh viên gửi đặt cùng 1 chuyên viên & khung giờ cùng lúc | High | Khóa bi quan `ConsultantEntity` (`PESSIMISTIC_WRITE`) theo thứ tự `id` tăng dần trước khi check & insert trong cùng `@Transactional`. |
| Deadlock khi 2 giỏ hàng chứa cặp chuyên viên `(A, B)` và `(B, A)` checkout đồng thời | High | Luôn sort `consultantIds` tăng dần trước khi gọi `lockByIdInOrderByIdAsc(...)`. |
| Thay đổi quyền `ADMIN` không được `CONFIRMED` làm fail các test cũ trong `AdminBookingControllerTest` / `BookingServiceTest` | Med | Cập nhật test có chủ đích ở Task 5–6: bổ sung test xác nhận Admin bị chặn `CONFIRMED` khi chuyên viên đã gắn tài khoản, vẫn được `REJECTED`, và vẫn được fallback khi `account_id == null`. |
| Tách booking theo chuyên viên ở checkout thay đổi chữ ký `createFromCart` (trả `List<BookingRecord>` thay vì `BookingRecord`) | Med | Kiểm tra toàn bộ caller (`BookingController`, `BookingServiceTest`) — thực tế controller hiện chỉ redirect `/booking/list` kèm flash attribute nên ít rủi ro, bổ sung flash message hiển thị số booking đã tạo nếu > 1. |
| Lệch múi giờ giữa server UTC và giờ Việt Nam (`UTC+7`) khi kiểm tra quá giờ trong ngày | Med | Dùng `Clock` cấu hình `ZoneId.of("Asia/Ho_Chi_Minh")` thay vì `LocalDate.now()`/`LocalTime.now()` trần. |
| Vi phạm CSP nếu thêm script chọn khung giờ ở Task 7 | Low | Nếu làm Task 7, đặt mã trong file `.js` ngoài dưới `src/main/resources/static/js/` và load qua `<script th:src="@{...}" defer>`, không có inline script/style. |

---

## Open Questions (Cần duyệt trước khi bắt đầu Task 1)

Xem bảng chi tiết trong [`docs/specs/consultant-time-slot-constraints-spec.md`](../docs/specs/consultant-time-slot-constraints-spec.md#11-open-questions-cần-người-dùng-chốt-trước-khi-sang-phase-2-plan):
- **OQ-1:** `PENDING + CONFIRMED` giữ chỗ (mặc định trong plan này) hay chỉ `CONFIRMED`?
- **OQ-2:** Chặn quá giờ **bắt đầu** trong ngày hôm nay (mặc định), quá giờ kết thúc, hay không chặn?
- **OQ-3:** Chỉ validate server-side (`OQ-3A`, bỏ qua Task 7) hay thêm UI disable khung giờ đã kín (`OQ-3B`, làm cả Task 7)?
- **OQ-4:** Tách lịch rảnh riêng chuyên viên sang phase sau (`OQ-4A`, mặc định) hay làm luôn?
- **OQ-5:** Admin chỉ `REJECTED` + fallback khi `account_id IS NULL` (`5A-1`, mặc định) hay cấm Admin `CONFIRMED` hoàn toàn (`5A-2`)? Checkout nhiều chuyên viên tách booking theo từng chuyên viên (`5B-1`, mặc định) hay thêm `item_status` trên `booking_items` (`5B-2`)?
