package poly.asmjav203.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import poly.asmjav203.model.Consultant;
import poly.asmjav203.service.BookingService;

@WebMvcTest(ConsultantScheduleController.class)
@Import(SecurityConfig.class)
class ConsultantScheduleControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BookingService bookingService;

    @Test
    @DisplayName("TC-CONS-001 — Khách chưa đăng nhập mở trang Lịch chuyên viên bị chuyển về Đăng nhập")
    @Tag("smoke")
    void schedule_anonymous_redirectsToLogin() throws Exception {
        mockMvc.perform(get("/consultant/schedule"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @DisplayName("TC-CONS-001 — Chặn Sinh viên truy cập trang Lịch làm việc chuyên viên (403)")
    @Tag("smoke")
    void schedule_studentRole_returnsForbidden() throws Exception {
        mockMvc.perform(get("/consultant/schedule").with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("TC-CONS-002 — Chuyên viên xem lịch được phân công và lọc theo trạng thái cùng ngày hẹn")
    @Tag("smoke")
    void schedule_consultantRoleLinked_rendersScheduleList() throws Exception {
        Consultant profile = new Consultant(1, "Nguyễn Minh Anh", "Hướng nghiệp", "Giới thiệu");
        LocalDate date = LocalDate.of(2026, 12, 22);
        when(bookingService.findConsultantProfile("cv@example.test")).thenReturn(Optional.of(profile));
        when(bookingService.findForConsultant("cv@example.test", BookingStatus.PENDING, date))
                .thenReturn(List.of(sampleBooking(101L, "PENDING")));
        when(bookingService.countPendingForConsultant("cv@example.test")).thenReturn(1L);

        mockMvc.perform(get("/consultant/schedule")
                        .param("status", "PENDING")
                        .param("date", "2026-12-22")
                        .with(user("cv@example.test").roles("CONSULTANT")))
                .andExpect(status().isOk())
                .andExpect(view().name("consultant/schedule/list"))
                .andExpect(model().attribute("consultantProfile", profile))
                .andExpect(model().attribute("pendingCount", 1L))
                .andExpect(model().attribute("selectedStatus", "PENDING"))
                .andExpect(model().attribute("selectedDate", date));
    }

    @Test
    @DisplayName("TC-CONS-003 — Tài khoản chưa liên kết hồ sơ chuyên viên vẫn mở trang an toàn kèm hướng dẫn")
    @Tag("regression")
    void schedule_unlinkedAccount_rendersUnlinkedNotice() throws Exception {
        when(bookingService.findConsultantProfile("admin@example.test")).thenReturn(Optional.empty());

        mockMvc.perform(get("/consultant/schedule").with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("consultant/schedule/list"))
                .andExpect(model().attribute("pendingCount", 0L));
    }

    @Test
    @DisplayName("TC-CONS-004 — Chuyên viên chỉ xem được chi tiết lịch của mình, chặn xem trộm lịch người khác (404)")
    @Tag("smoke")
    void detail_ownedReturns200AndUnownedReturns404() throws Exception {
        BookingDetail detail = new BookingDetail(
                sampleBooking(101L, "PENDING"), 60, LocalDateTime.of(2026, 12, 12, 10, 0), List.of());
        when(bookingService.findDetailForConsultant(101L, "cv@example.test")).thenReturn(Optional.of(detail));
        when(bookingService.findConsultantProfile("cv@example.test")).thenReturn(Optional.empty());
        when(bookingService.findDetailForConsultant(999L, "cv@example.test")).thenReturn(Optional.empty());

        mockMvc.perform(get("/consultant/schedule/101").with(user("cv@example.test").roles("CONSULTANT")))
                .andExpect(status().isOk())
                .andExpect(view().name("consultant/schedule/detail"))
                .andExpect(model().attribute("bookingDetail", detail))
                .andExpect(content().string(containsString("value=\"CONFIRMED\"")));

        mockMvc.perform(get("/consultant/schedule/999").with(user("cv@example.test").roles("CONSULTANT")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("TC-CONS-005 — Chặn chuyên viên duyệt lịch khi yêu cầu thiếu mã bảo mật form (CSRF)")
    @Tag("regression")
    void updateStatus_missingCsrf_returnsForbidden() throws Exception {
        mockMvc.perform(post("/consultant/schedule/101/status")
                        .param("status", "CONFIRMED")
                        .with(user("cv@example.test").roles("CONSULTANT")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("TC-CONS-006 — Chuyên viên xác nhận lịch hẹn được phân công thành công kèm thông báo")
    @Tag("smoke")
    void updateStatus_validConfirm_redirectsWithFlash() throws Exception {
        when(bookingService.updateStatusForConsultant(101L, BookingStatus.CONFIRMED, "Đã xác nhận", "cv@example.test"))
                .thenReturn(BookingDecisionResult.UPDATED);

        mockMvc.perform(post("/consultant/schedule/101/status")
                        .param("status", "CONFIRMED")
                        .param("note", "Đã xác nhận")
                        .param("returnTo", "detail")
                        .with(csrf())
                        .with(user("cv@example.test").roles("CONSULTANT")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/consultant/schedule/101"))
                .andExpect(flash().attribute("bookingStatusUpdated", true));

        verify(bookingService).updateStatusForConsultant(101L, BookingStatus.CONFIRMED, "Đã xác nhận", "cv@example.test");
    }

    @Test
    @DisplayName("TC-CONS-009 — Hiện cảnh báo đỏ khi chuyên viên bấm xác nhận trùng khung giờ đã có lịch")
    @Tag("regression")
    void updateStatus_slotConflict_redirectsWithSlotConflictFlash() throws Exception {
        when(bookingService.updateStatusForConsultant(101L, BookingStatus.CONFIRMED, null, "cv@example.test"))
                .thenReturn(BookingDecisionResult.SLOT_CONFLICT);

        mockMvc.perform(post("/consultant/schedule/101/status")
                        .param("status", "CONFIRMED")
                        .param("returnTo", "detail")
                        .with(csrf())
                        .with(user("cv@example.test").roles("CONSULTANT")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/consultant/schedule/101"))
                .andExpect(flash().attribute("bookingSlotConflict", true));
    }

    @Test
    @DisplayName("TC-CONS-008 — Từ chối ghi chú duyệt lịch của chuyên viên khi vượt quá 500 ký tự")
    @Tag("regression")
    void updateStatus_noteTooLong_redirectsWithWarningWithoutCallingService() throws Exception {
        mockMvc.perform(post("/consultant/schedule/101/status")
                        .param("status", "REJECTED")
                        .param("note", "x".repeat(501))
                        .with(csrf())
                        .with(user("cv@example.test").roles("CONSULTANT")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/consultant/schedule"))
                .andExpect(flash().attribute("bookingNoteTooLong", true));

        verify(bookingService, never()).updateStatusForConsultant(eq(101L), any(), any(), any());
    }

    private static BookingRecord sampleBooking(long id, String status) {
        BookingItemRecord item = new BookingItemRecord(
                1L,
                "Khám phá thế mạnh",
                "Nguyễn Minh Anh",
                BigDecimal.valueOf(450000),
                60,
                LocalDate.of(2026, 12, 22),
                "09:00–11:00",
                "Cần tư vấn CV");
        return new BookingRecord(id, "Nguyễn Văn A", "student@example.test", List.of(item), LocalDate.now(), status);
    }
}
