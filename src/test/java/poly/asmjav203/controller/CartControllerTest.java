package poly.asmjav203.controller;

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
import poly.asmjav203.model.CartView;
import poly.asmjav203.service.ShoppingCartService;
import poly.asmjav203.service.ShoppingCartService.AddResult;

@WebMvcTest(CartController.class)
@Import(SecurityConfig.class)
class CartControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ShoppingCartService cartService;

    @Test
    @DisplayName("TC-CART-001 — Khách chưa đăng nhập mở Giỏ hàng bị chuyển về trang Đăng nhập")
    @Tag("smoke")
    void view_anonymous_redirectsToLogin() throws Exception {
        mockMvc.perform(get("/cart"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @DisplayName("TC-CART-001 — Chặn tài khoản chỉ có quyền Quản trị viên sử dụng Giỏ hàng Sinh viên (403)")
    @Tag("regression")
    void cartEndpoints_adminOnly_returnsForbidden() throws Exception {
        mockMvc.perform(get("/cart").with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/cart/items")
                        .param("packageId", "1")
                        .with(csrf())
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("TC-CART-002 — Sinh viên xem trang Giỏ hàng và danh sách gói đã chọn")
    @Tag("smoke")
    void view_student_rendersCart() throws Exception {
        when(cartService.findCart("student@example.test"))
                .thenReturn(new CartView(null, List.of(), BigDecimal.ZERO));

        mockMvc.perform(get("/cart").with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(view().name("cart/list"))
                .andExpect(model().attributeExists("cart"));
    }

    @Test
    @DisplayName("TC-CART-003 — Chặn thêm gói vào giỏ hàng khi thiếu mã bảo mật form (CSRF)")
    @Tag("regression")
    void add_missingCsrf_returnsForbidden() throws Exception {
        mockMvc.perform(post("/cart/items")
                        .param("packageId", "1")
                        .with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("TC-CART-003 — Sinh viên thêm gói tư vấn vào giỏ thành công kèm thông báo")
    @Tag("smoke")
    void add_studentWithCsrf_redirectsWithFlash() throws Exception {
        when(cartService.addPackage(1, "student@example.test")).thenReturn(AddResult.ADDED);

        mockMvc.perform(post("/cart/items")
                        .param("packageId", "1")
                        .with(csrf())
                        .with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/cart"))
                .andExpect(flash().attribute("cartItemAdded", true));

        verify(cartService).addPackage(1, "student@example.test");
    }

    @Test
    @DisplayName("TC-CART-005 — Sinh viên xóa gói khỏi giỏ hàng của mình thành công kèm thông báo")
    @Tag("smoke")
    void remove_studentWithCsrf_redirectsWithFlash() throws Exception {
        when(cartService.removeItem(9L, "student@example.test")).thenReturn(true);

        mockMvc.perform(post("/cart/items/9/remove")
                        .with(csrf())
                        .with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/cart"))
                .andExpect(flash().attribute("cartItemRemoved", true));
    }
}
