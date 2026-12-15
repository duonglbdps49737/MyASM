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
    @DisplayName("Anonymous truy cập /admin/bookings bị chuyển hướng login")
    @Tag("smoke")
    void list_anonymous_redirectsToLogin() throws Exception {
        mockMvc.perform(get("/admin/bookings"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @DisplayName("STUDENT truy cập /admin/bookings bị chặn 403")
    @Tag("smoke")
    void list_studentRole_returnsForbidden() throws Exception {
        mockMvc.perform(get("/admin/bookings").with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ADMIN lọc /admin/bookings?status=PENDING hiển thị đúng selectedStatus và pendingCount")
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
    @DisplayName("POST /admin/bookings/{id}/status thiếu CSRF bị chặn 403")
    @Tag("regression")
    void updateStatus_missingCsrf_returnsForbidden() throws Exception {
        mockMvc.perform(post("/admin/bookings/1/status")
                        .param("status", "CONFIRMED")
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ADMIN cập nhật trạng thái kèm ghi chú hợp lệ")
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
    @DisplayName("ADMIN bấm CONFIRMED cho booking đã có chuyên viên gắn tài khoản nhận flash bookingConsultantApprovalRequired")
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
    @DisplayName("ADMIN gặp xung đột khung giờ khi duyệt fallback nhận flash bookingSlotConflict")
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
    @DisplayName("Trang /admin/bookings và /admin/bookings/{id} ẩn nút CONFIRMED khi booking chờ chuyên viên duyệt")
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
    @DisplayName("ADMIN gửi ghi chú > 500 ký tự không gọi service và báo lỗi")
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
    @DisplayName("GET /admin/bookings/{id} trả 404 khi booking không tồn tại")
    @Tag("regression")
    void detail_notFound_returns404() throws Exception {
        when(bookingService.findDetailById(999L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/admin/bookings/999").with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("GET /admin/bookings/{id} hiển thị chi tiết booking và lịch sử cho ADMIN")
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
    @DisplayName("STUDENT truy cập /admin/bookings/{id} bị chặn 403")
    @Tag("regression")
    void detail_studentRole_returnsForbidden() throws Exception {
        mockMvc.perform(get("/admin/bookings/101").with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isForbidden());
    }
}
