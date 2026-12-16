package poly.asmjav203.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import poly.asmjav203.config.SecurityConfig;
import poly.asmjav203.model.BookingDecisionResult;
import poly.asmjav203.model.BookingDetail;
import poly.asmjav203.model.BookingItemRecord;
import poly.asmjav203.model.BookingRecord;
import poly.asmjav203.model.BookingStatus;
import poly.asmjav203.model.BookingStatusHistoryEntry;
import poly.asmjav203.service.BookingService;

@WebMvcTest(AdminBookingController.class)
@Import(SecurityConfig.class)
class AdminBookingControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BookingService bookingService;

    @Test
    @DisplayName("TC-ADM-001 — Khách chưa đăng nhập mở trang Quản trị lịch hẹn bị chuyển về Đăng nhập")
    @Tag("smoke")
    void list_anonymous_redirectsToLogin() throws Exception {
        mockMvc.perform(get("/admin/bookings"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @DisplayName("TC-ADM-001 — Chặn Sinh viên truy cập danh sách Quản trị lịch hẹn (lỗi 403)")
    @Tag("smoke")
    void list_studentRole_returnsForbidden() throws Exception {
        mockMvc.perform(get("/admin/bookings").with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("TC-ADM-002 — Quản trị viên lọc lịch hẹn theo trạng thái Chờ duyệt và xem số lượng chờ xử lý")
    @Tag("smoke")
    void list_adminWithStatusFilter_populatesModel() throws Exception {
        when(bookingService.findAll(BookingStatus.PENDING)).thenReturn(List.of());
        when(bookingService.countPending()).thenReturn(3L);

        mockMvc.perform(get("/admin/bookings")
                        .param("status", "PENDING")
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/bookings/list"))
                .andExpect(model().attribute("pendingCount", 3L))
                .andExpect(model().attribute("selectedStatus", "PENDING"));

        verify(bookingService).findAll(BookingStatus.PENDING);
    }

    @Test
    @DisplayName("TC-ADM-005 — Chặn Quản trị viên đổi trạng thái lịch hẹn khi thiếu mã bảo mật form (CSRF)")
    @Tag("regression")
    void updateStatus_missingCsrf_returnsForbidden() throws Exception {
        mockMvc.perform(post("/admin/bookings/1/status")
                        .param("status", "CONFIRMED")
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("TC-ADM-004 — Quản trị viên xử lý lịch hẹn kèm ghi chú hợp lệ và hiện thông báo thành công")
    @Tag("smoke")
    void updateStatus_adminWithValidNote_redirectsWithSuccessFlash() throws Exception {
        when(bookingService.updateStatus(1L, BookingStatus.CONFIRMED, "Hẹn gặp đúng giờ", "admin@example.test"))
                .thenReturn(BookingDecisionResult.UPDATED);

        mockMvc.perform(post("/admin/bookings/1/status")
                        .param("status", "CONFIRMED")
                        .param("note", "Hẹn gặp đúng giờ")
                        .with(csrf())
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/admin/bookings"))
                .andExpect(flash().attribute("bookingStatusUpdated", true));
    }

    @Test
    @DisplayName("TC-ADM-021 — Chặn Quản trị viên tự xác nhận lịch của chuyên viên đã gắn tài khoản")
    @Tag("regression")
    void updateStatus_consultantApprovalRequired_redirectsWithFlash() throws Exception {
        when(bookingService.updateStatus(1L, BookingStatus.CONFIRMED, null, "admin@example.test"))
                .thenReturn(BookingDecisionResult.CONSULTANT_APPROVAL_REQUIRED);

        mockMvc.perform(post("/admin/bookings/1/status")
                        .param("status", "CONFIRMED")
                        .with(csrf())
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/admin/bookings"))
                .andExpect(flash().attribute("bookingConsultantApprovalRequired", true));
    }

    @Test
    @DisplayName("TC-ADM-021 — Báo cảnh báo trùng lịch khi Quản trị viên duyệt thay (chuyên viên chưa gắn tài khoản)")
    @Tag("regression")
    void updateStatus_slotConflict_redirectsWithFlash() throws Exception {
        when(bookingService.updateStatus(1L, BookingStatus.CONFIRMED, null, "admin@example.test"))
                .thenReturn(BookingDecisionResult.SLOT_CONFLICT);

        mockMvc.perform(post("/admin/bookings/1/status")
                        .param("status", "CONFIRMED")
                        .param("returnTo", "detail")
                        .with(csrf())
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/admin/bookings/1"))
                .andExpect(flash().attribute("bookingSlotConflict", true));
    }

    @Test
    @DisplayName("TC-ADM-021 — Giao diện Quản trị ẩn nút Xác nhận và giữ nút Từ chối khi lịch chờ chuyên viên duyệt")
    @Tag("regression")
    void views_consultantApprovalRequired_hidesConfirmButtonAndKeepsReject() throws Exception {
        BookingRecord awaitingConsultant = new BookingRecord(
                201L,
                "Nguyễn Văn A",
                "student@example.test",
                List.of(new BookingItemRecord(
                        1L, "Gói 1", "Nguyễn Minh Anh", BigDecimal.valueOf(450000),
                        60, LocalDate.of(2026, 12, 20), "09:00–11:00", null)),
                LocalDate.of(2026, 12, 15),
                "PENDING",
                true);
        BookingDetail detail = new BookingDetail(
                awaitingConsultant, 60, LocalDateTime.of(2026, 12, 15, 9, 0), List.of());

        when(bookingService.findAll(null)).thenReturn(List.of(awaitingConsultant));
        when(bookingService.countPending()).thenReturn(1L);
        when(bookingService.findDetailById(201L)).thenReturn(Optional.of(detail));

        mockMvc.perform(get("/admin/bookings").with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("value=\"CONFIRMED\""))))
                .andExpect(content().string(containsString("value=\"REJECTED\"")));

        mockMvc.perform(get("/admin/bookings/201").with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("value=\"CONFIRMED\""))))
                .andExpect(content().string(containsString("value=\"REJECTED\"")));
    }

    @Test
    @DisplayName("TC-ADM-005 — Chặn Quản trị viên nhập ghi chú xử lý vượt quá 500 ký tự")
    @Tag("regression")
    void updateStatus_noteExceeds500Chars_redirectsWithNoteError() throws Exception {
        mockMvc.perform(post("/admin/bookings/1/status")
                        .param("status", "REJECTED")
                        .param("note", "x".repeat(501))
                        .with(csrf())
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/admin/bookings"))
                .andExpect(flash().attribute("bookingNoteTooLong", true));

        verify(bookingService, never()).updateStatus(anyLong(), any(), anyString(), anyString());
    }

    @Test
    @DisplayName("TC-ADM-003 — Trả lỗi 404 khi Quản trị viên mở chi tiết lịch hẹn không tồn tại")
    @Tag("regression")
    void detail_notFound_returns404() throws Exception {
        when(bookingService.findDetailById(999L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/admin/bookings/999").with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("TC-ADM-003 — Quản trị viên xem đầy đủ chi tiết lịch hẹn, tổng thời lượng và lịch sử xử lý")
    @Tag("smoke")
    void detail_found_rendersDetailView() throws Exception {
        BookingDetail detail = new BookingDetail(
                new BookingRecord(
                        101L,
                        "Nguyễn Văn A",
                        "student@example.test",
                        "Khám phá thế mạnh nghề nghiệp",
                        "Nguyễn Minh Anh",
                        BigDecimal.valueOf(450000),
                        LocalDate.of(2026, 12, 20),
                        "09:00–11:00",
                        "Cần tư vấn",
                        LocalDate.of(2026, 12, 11),
                        "PENDING"),
                60,
                LocalDateTime.of(2026, 12, 11, 9, 30),
                List.of(new BookingStatusHistoryEntry(
                        1L,
                        null,
                        "PENDING",
                        "student@example.test",
                        "Nguyễn Văn A",
                        LocalDateTime.of(2026, 12, 11, 9, 30),
                        null)));
        when(bookingService.findDetailById(101L)).thenReturn(Optional.of(detail));

        mockMvc.perform(get("/admin/bookings/101").with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/bookings/detail"))
                .andExpect(model().attribute("bookingDetail", detail));
    }

    @Test
    @DisplayName("TC-ADM-001 — Chặn Sinh viên mở trang chi tiết Quản trị lịch hẹn (lỗi 403)")
    @Tag("regression")
    void detail_studentRole_returnsForbidden() throws Exception {
        mockMvc.perform(get("/admin/bookings/101").with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isForbidden());
    }
}
