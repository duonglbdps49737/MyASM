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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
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
import poly.asmjav203.service.BookingService;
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
    @DisplayName("Tài khoản chỉ có ADMIN bị chặn 403 ở /booking/**")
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
    @DisplayName("POST /booking/save từ chối preferredTime ngoài 3 khung giờ cho phép")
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
    @DisplayName("GET /booking/checkout chuyển về /cart khi giỏ rỗng")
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
    @DisplayName("POST /booking/checkout lỗi validation giữ link đổi ngôn ngữ tại /booking/checkout")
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
    @DisplayName("POST /booking/checkout hợp lệ gọi createFromCart và chuyển về /booking/list")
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
}
