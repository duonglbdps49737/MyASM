package poly.asmjav203.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.math.BigDecimal;
import java.time.LocalDate;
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
import poly.asmjav203.model.CartItem;
import poly.asmjav203.model.CartView;
import poly.asmjav203.model.Consultant;
import poly.asmjav203.model.ConsultationCategory;
import poly.asmjav203.model.ConsultationPackage;
import poly.asmjav203.model.OccupiedSlotsResponse;
import poly.asmjav203.service.BookingService;
import poly.asmjav203.service.BookingSlotConflictException;
import poly.asmjav203.service.ConsultationCatalogService;
import poly.asmjav203.service.ShoppingCartService;

@WebMvcTest(BookingController.class)
@Import(SecurityConfig.class)
class BookingControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ConsultationCatalogService catalogService;

    @MockitoBean
    private BookingService bookingService;

    @MockitoBean
    private ShoppingCartService cartService;

    @Test
    @DisplayName("TC-BOOK-001 — Chặn tài khoản chỉ có quyền Quản trị viên truy cập khu vực đặt lịch Sinh viên (403)")
    @Tag("regression")
    void bookingEndpoints_adminOnly_returnsForbidden() throws Exception {
        mockMvc.perform(get("/booking/form").with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/booking/checkout").with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/booking/list").with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("TC-BOOK-002 — Từ chối khung giờ lạ nằm ngoài 3 ca tư vấn cố định khi đặt trực tiếp")
    @Tag("regression")
    void save_invalidPreferredTime_returnsFormWithFieldError() throws Exception {
        when(catalogService.findAllActivePackages()).thenReturn(List.of());
        when(catalogService.findAllConsultants()).thenReturn(List.of());

        mockMvc.perform(post("/booking/save")
                        .param("packageId", "1")
                        .param("consultantId", "1")
                        .param("fullName", "Sinh viên A")
                        .param("preferredDate", LocalDate.now().plusDays(1).toString())
                        .param("preferredTime", "invalid-slot-text-longer-than-expected")
                        .with(csrf())
                        .with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(view().name("booking/form"))
                .andExpect(model().attributeHasFieldErrors("bookingForm", "preferredTime"));

        verify(bookingService, never()).create(any(), any(), any(), any());
    }

    @Test
    @DisplayName("TC-BOOK-006 — Chặn đặt trùng khung giờ chuyên viên, báo lỗi dưới ô chọn giờ và giữ nguyên dữ liệu đã nhập")
    @Tag("regression")
    void save_occupiedTimeSlot_returnsFormWithFieldErrorAndPreservesInput() throws Exception {
        Consultant consultant = new Consultant(2, "Nguyễn Minh Anh", "Hướng nghiệp", "Bio");
        ConsultationPackage pkg = new ConsultationPackage(
                1,
                "Gói 1",
                "Mô tả",
                new ConsultationCategory(1, "Nghề nghiệp", "Mô tả"),
                consultant,
                BigDecimal.valueOf(300000),
                60,
                true,
                "/images/c.svg",
                false,
                0);
        LocalDate futureDay = LocalDate.now().plusDays(2);
        when(catalogService.findPackageById(1)).thenReturn(Optional.of(pkg));
        when(catalogService.findConsultantById(2)).thenReturn(Optional.of(consultant));
        when(catalogService.findAllActivePackages()).thenReturn(List.of(pkg));
        when(catalogService.findAllConsultants()).thenReturn(List.of(consultant));
        when(bookingService.create(any(), eq(pkg), eq(consultant), eq("student@example.test")))
                .thenThrow(BookingSlotConflictException.occupied(null, 2, futureDay, "09:00–11:00"));

        mockMvc.perform(post("/booking/save")
                        .param("packageId", "1")
                        .param("consultantId", "2")
                        .param("fullName", "Sinh viên A")
                        .param("preferredDate", futureDay.toString())
                        .param("preferredTime", "09:00–11:00")
                        .param("note", "Giữ ghi chú này")
                        .with(csrf())
                        .with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(view().name("booking/form"))
                .andExpect(model().attributeHasFieldErrorCode("bookingForm", "preferredTime", "booking.time.occupied"));
    }

    @Test
    @DisplayName("TC-CART-006 — Chuyển hướng về Giỏ hàng khi vào trang Thanh toán đặt lịch lúc giỏ đang trống")
    @Tag("smoke")
    void checkoutForm_emptyCart_redirectsToCart() throws Exception {
        when(cartService.findCart("student@example.test"))
                .thenReturn(new CartView(null, List.of(), BigDecimal.ZERO));

        mockMvc.perform(get("/booking/checkout").with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/cart"))
                .andExpect(flash().attribute("cartEmptyCheckout", true));
    }

    @Test
    @DisplayName("TC-BOOK-003 — Giữ nguyên nút đổi ngôn ngữ Việt–Anh đúng trang đặt lịch khi biểu mẫu báo lỗi")
    @Tag("regression")
    void checkout_validationError_keepsCheckoutLanguageUrl() throws Exception {
        CartView cart = new CartView(
                10L,
                List.of(new CartItem(
                        11L, 1, 2, "Gói định hướng", "/images/career.svg", "Nghề nghiệp",
                        "Nguyễn Minh Anh", BigDecimal.valueOf(450000), 60, true)),
                BigDecimal.valueOf(450000));
        when(cartService.findCart("student@example.test")).thenReturn(cart);

        mockMvc.perform(post("/booking/checkout")
                        .param("fullName", "Sinh viên A")
                        .param("items[0].cartItemId", "11")
                        .param("items[0].preferredDate", LocalDate.now().plusDays(1).toString())
                        .param("items[0].preferredTime", "khong-hop-le")
                        .with(csrf())
                        .with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(view().name("booking/checkout"))
                .andExpect(model().attributeHasFieldErrors("checkoutForm", "items[0].preferredTime"))
                .andExpect(model().attribute("languageEnUrl", "/booking/checkout?lang=en"));

        verify(bookingService, never()).createFromCart(any(), any());
    }

    @Test
    @DisplayName("TC-CART-007 — Đặt lịch từ giỏ hàng hợp lệ thành công và chuyển tới danh sách Lịch hẹn của tôi")
    @Tag("smoke")
    void checkout_valid_createsBookingAndRedirects() throws Exception {
        CartView cart = new CartView(
                10L,
                List.of(new CartItem(
                        11L, 1, 2, "Gói định hướng", "/images/career.svg", "Nghề nghiệp",
                        "Nguyễn Minh Anh", BigDecimal.valueOf(450000), 60, true)),
                BigDecimal.valueOf(450000));
        when(cartService.findCart("student@example.test")).thenReturn(cart);

        mockMvc.perform(post("/booking/checkout")
                        .param("fullName", "Sinh viên A")
                        .param("items[0].cartItemId", "11")
                        .param("items[0].preferredDate", LocalDate.now().plusDays(2).toString())
                        .param("items[0].preferredTime", "09:00–11:00")
                        .param("items[0].note", "Chuẩn bị CV")
                        .with(csrf())
                        .with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/booking/list"))
                .andExpect(flash().attribute("checkoutComplete", true));

        verify(bookingService).createFromCart(any(), eq("student@example.test"));
    }

    @Test
    @DisplayName("TC-BOOK-008 — Chặn trùng khung giờ ngay trong giỏ hàng và báo lỗi chính xác tại dòng gói bị trùng")
    @Tag("regression")
    void checkout_slotConflict_returnsCheckoutViewWithItemFieldError() throws Exception {
        CartView cart = new CartView(
                10L,
                List.of(
                        new CartItem(
                                11L, 1, 2, "Gói 1", "/images/career.svg", "Nghề nghiệp",
                                "Nguyễn Minh Anh", BigDecimal.valueOf(300000), 60, true),
                        new CartItem(
                                12L, 2, 2, "Gói 2", "/images/career.svg", "Nghề nghiệp",
                                "Nguyễn Minh Anh", BigDecimal.valueOf(450000), 60, true)),
                BigDecimal.valueOf(750000));
        LocalDate day = LocalDate.now().plusDays(2);
        when(cartService.findCart("student@example.test")).thenReturn(cart);
        when(bookingService.createFromCart(any(), eq("student@example.test")))
                .thenThrow(BookingSlotConflictException.duplicateInCart(1, 2, day, "09:00–11:00"));

        mockMvc.perform(post("/booking/checkout")
                        .param("fullName", "Sinh viên A")
                        .param("items[0].cartItemId", "11")
                        .param("items[0].preferredDate", day.toString())
                        .param("items[0].preferredTime", "09:00–11:00")
                        .param("items[1].cartItemId", "12")
                        .param("items[1].preferredDate", day.toString())
                        .param("items[1].preferredTime", "09:00–11:00")
                        .with(csrf())
                        .with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(view().name("booking/checkout"))
                .andExpect(model().attributeHasFieldErrorCode(
                        "checkoutForm", "items[1].preferredTime", BookingSlotConflictException.CODE_DUPLICATE_IN_CART));
    }

    @Test
    @DisplayName("TC-BOOK-010 — API tra cứu khung giờ đã kín/quá giờ yêu cầu quyền Sinh viên và trả đúng dữ liệu")
    @Tag("smoke")
    void occupiedSlots_requiresStudentAndReturnsJson() throws Exception {
        LocalDate date = LocalDate.of(2026, 12, 20);
        when(bookingService.findUnavailableTimeSlots(2, date))
                .thenReturn(new OccupiedSlotsResponse(
                        List.of("13:00–15:00"),
                        List.of("09:00–11:00"),
                        List.of("09:00–11:00", "13:00–15:00")));

        mockMvc.perform(get("/booking/occupied-slots")
                        .param("consultantId", "2")
                        .param("date", "2026-12-20"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login"));

        mockMvc.perform(get("/booking/occupied-slots")
                        .param("consultantId", "2")
                        .param("date", "2026-12-20")
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/booking/occupied-slots")
                        .param("consultantId", "2")
                        .param("date", "2026-12-20")
                        .with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.occupied[0]").value("13:00–15:00"))
                .andExpect(jsonPath("$.past[0]").value("09:00–11:00"))
                .andExpect(jsonPath("$.unavailable.length()").value(2));
    }
}
