package poly.asmjav203.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import jakarta.servlet.http.Cookie;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.PostMapping;
import poly.asmjav203.config.SecurityConfig;
import poly.asmjav203.model.RegistrationForm;
import poly.asmjav203.service.AccountService;
import poly.asmjav203.service.PasswordResetService;

@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
class AuthControllerTest {
    private static final Locale VIETNAMESE = Locale.forLanguageTag("vi");
    private static final String EMAIL = "qa.student@example.test";
    private static final String FULL_NAME = "QA Student";
    private static final String PASSWORD = "QaPass123!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MessageSource messageSource;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private AccountService accountService;

    @MockitoBean
    private PasswordResetService passwordResetService;

    private ResultActions submitRegistration(
            String email, String fullName, String password, String confirmPassword) throws Exception {
        return mockMvc.perform(post("/register")
                .locale(VIETNAMESE)
                .with(csrf())
                .param("email", email)
                .param("fullName", fullName)
                .param("password", password)
                .param("confirmPassword", confirmPassword));
    }

    /**
     * Controller errors are added with message codes only (no default message), so the
     * assertion resolves every field error through the application's MessageSource.
     */
    private void assertFieldError(MvcResult result, String field, String expectedMessage) {
        Object value = result.getModelAndView().getModel()
                .get(BindingResult.MODEL_KEY_PREFIX + "registrationForm");
        assertNotNull(value, "Trang đăng ký phải trả về kết quả kiểm tra form.");
        BindingResult bindingResult = (BindingResult) value;
        boolean found = hasFieldError(bindingResult, field, expectedMessage);
        assertTrue(found, "Trường '" + field + "' phải có lỗi: " + expectedMessage);
    }

    private boolean hasFieldError(BindingResult bindingResult, String field, String expectedMessage) {
        return bindingResult.getFieldErrors(field).stream()
                .map(error -> messageSource.getMessage(error, VIETNAMESE))
                .anyMatch(expectedMessage::equals);
    }

    private static String emailWithLength(int length) {
        int finalLabelLength = length - 193;
        return "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63) + "."
                + "d".repeat(finalLabelLength);
    }

    @Nested
    @DisplayName("Kiểm tra email đăng ký")
    class EmailValidationTests {

        @ParameterizedTest(name = "{0}: email dài {1} ký tự")
        @MethodSource("emailLengthCases")
        @DisplayName("TC-AUTH-001..003 — Kiểm tra giới hạn độ dài email đăng ký (253 / 254 / 255 ký tự)")
        @Tag("regression")
        void createAccount_emailLengthBoundary_expectedResult(
                String tcId, int length, boolean accepted) throws Exception {
            String email = emailWithLength(length);

            if (accepted) {
                submitRegistration(email, FULL_NAME, PASSWORD, PASSWORD)
                        .andExpect(status().isFound())
                        .andExpect(header().string("Location", "/login?registered"));
                verify(accountService).register(email, FULL_NAME, PASSWORD);
                return;
            }

            MvcResult result = submitRegistration(email, FULL_NAME, PASSWORD, PASSWORD)
                    .andExpect(status().isOk())
                    .andExpect(view().name("auth/register"))
                    .andReturn();
            assertFieldError(result, "email", "Email không được vượt quá 254 ký tự.");
            verifyNoInteractions(accountService);
        }

        private static Stream<Arguments> emailLengthCases() {
            return Stream.of(
                    Arguments.of("TC-AUTH-001", 253, true),
                    Arguments.of("TC-AUTH-002", 254, true),
                    Arguments.of("TC-AUTH-003", 255, false));
        }

        @Test
        @DisplayName("TC-AUTH-004 — Báo lỗi bắt buộc nhập khi bỏ trống ô email lúc đăng ký")
        @Tag("smoke")
        void createAccount_blankEmail_returnsRequiredMessage() throws Exception {
            MvcResult result = submitRegistration("", FULL_NAME, PASSWORD, PASSWORD)
                    .andExpect(status().isOk())
                    .andExpect(view().name("auth/register"))
                    .andReturn();

            assertFieldError(result, "email", "Vui lòng nhập email.");
            verifyNoInteractions(accountService);
        }

        @Test
        @DisplayName("TC-AUTH-005 — Báo lỗi khi nhập email sai định dạng (thiếu ký tự @)")
        @Tag("regression")
        void createAccount_malformedEmail_returnsFormatMessage() throws Exception {
            MvcResult result = submitRegistration("qa.example.test", FULL_NAME, PASSWORD, PASSWORD)
                    .andExpect(status().isOk())
                    .andExpect(view().name("auth/register"))
                    .andReturn();

            assertFieldError(result, "email", "Email chưa đúng định dạng.");
            verifyNoInteractions(accountService);
        }
    }

    @Nested
    @DisplayName("Kiểm tra độ dài và nội dung mật khẩu")
    class PasswordValidationTests {

        @ParameterizedTest(name = "{0}: mật khẩu dài {1} ký tự")
        @MethodSource("passwordLengthCases")
        @DisplayName("TC-AUTH-006..011 — Kiểm tra các mốc độ dài mật khẩu (7 / 8 / 9 / 71 / 72 / 73 ký tự)")
        @Tag("regression")
        void createAccount_passwordLengthBoundary_expectedResult(
                String tcId, int length, boolean accepted) throws Exception {
            String password = "A".repeat(length);

            if (accepted) {
                submitRegistration(EMAIL, FULL_NAME, password, password)
                        .andExpect(status().isFound())
                        .andExpect(header().string("Location", "/login?registered"));
                verify(accountService).register(EMAIL, FULL_NAME, password);
                return;
            }

            MvcResult result = submitRegistration(EMAIL, FULL_NAME, password, password)
                    .andExpect(status().isOk())
                    .andExpect(view().name("auth/register"))
                    .andReturn();
            assertFieldError(result, "password", "Mật khẩu cần có từ 8 đến 72 ký tự.");
            assertFieldError(result, "confirmPassword", "Mật khẩu cần có từ 8 đến 72 ký tự.");

            if (length == 73) {
                assertFieldError(
                        result,
                        "password",
                        "Mật khẩu quá dài khi mã hóa. Hãy dùng tối đa 72 byte UTF-8.");
            }
            verifyNoInteractions(accountService);
        }

        private static Stream<Arguments> passwordLengthCases() {
            return Stream.of(
                    Arguments.of("TC-AUTH-006", 7, false),
                    Arguments.of("TC-AUTH-007", 8, true),
                    Arguments.of("TC-AUTH-008", 9, true),
                    Arguments.of("TC-AUTH-009", 71, true),
                    Arguments.of("TC-AUTH-010", 72, true),
                    Arguments.of("TC-AUTH-011", 73, false));
        }

        @Test
        @DisplayName("TC-AUTH-012 — Báo lỗi khi mật khẩu nhập lại không khớp và không tạo tài khoản")
        @Tag("regression")
        void createAccount_differentConfirmation_returnsMismatchMessage() throws Exception {
            MvcResult result = submitRegistration(EMAIL, FULL_NAME, "QaPass123!", "QaPass124!")
                    .andExpect(status().isOk())
                    .andExpect(view().name("auth/register"))
                    .andReturn();

            assertFieldError(result, "confirmPassword", "Mật khẩu nhập lại chưa khớp.");
            verifyNoInteractions(accountService);
        }

        @ParameterizedTest(name = "{0}: mật khẩu {1} byte UTF-8")
        @MethodSource("utf8PasswordCases")
        @DisplayName("TC-AUTH-013..015 — Kiểm tra giới hạn 72 byte UTF-8 cho mật khẩu có dấu tiếng Việt (71 / 72 / 73 byte)")
        @Tag("regression")
        void createAccount_utf8PasswordByteBoundary_expectedResult(
                String tcId, String password, boolean accepted) throws Exception {
            if (accepted) {
                submitRegistration(EMAIL, FULL_NAME, password, password)
                        .andExpect(status().isFound())
                        .andExpect(header().string("Location", "/login?registered"));
                verify(accountService).register(EMAIL, FULL_NAME, password);
                return;
            }

            MvcResult result = submitRegistration(EMAIL, FULL_NAME, password, password)
                    .andExpect(status().isOk())
                    .andExpect(view().name("auth/register"))
                    .andReturn();

            assertFieldError(
                    result,
                    "password",
                    "Mật khẩu quá dài khi mã hóa. Hãy dùng tối đa 72 byte UTF-8.");
            BindingResult bindingResult = (BindingResult) result.getModelAndView().getModel()
                    .get(BindingResult.MODEL_KEY_PREFIX + "registrationForm");
            assertFalse(
                    hasFieldError(bindingResult, "confirmPassword", "Mật khẩu quá dài khi mã hóa. Hãy dùng tối đa 72 byte UTF-8."),
                    "Lỗi giới hạn byte chỉ gắn với trường password.");
            verifyNoInteractions(accountService);
        }

        private static Stream<Arguments> utf8PasswordCases() {
            return Stream.of(
                    Arguments.of("TC-AUTH-013", "A".repeat(69) + "é", true),
                    Arguments.of("TC-AUTH-014", "A".repeat(70) + "é", true),
                    Arguments.of("TC-AUTH-015", "A".repeat(71) + "é", false));
        }
    }

    @Nested
    @DisplayName("Kiểm tra luồng đăng ký và route")
    class RegistrationWorkflowTests {

        @Test
        @DisplayName("TC-AUTH-016 — Đăng ký tài khoản hợp lệ thành công và chuyển sang trang Đăng nhập")
        @Tag("smoke")
        void createAccount_validForm_redirectsToRegisteredLogin() throws Exception {
            submitRegistration(EMAIL, FULL_NAME, PASSWORD, PASSWORD)
                    .andExpect(status().isFound())
                    .andExpect(header().string("Location", "/login?registered"));

            verify(accountService).register(EMAIL, FULL_NAME, PASSWORD);
        }

        @Test
        @DisplayName("TC-AUTH-017 — Xác nhận đường dẫn đăng ký thực tế là /register (ghi nhận khác biệt đề bài)")
        @Tag("regression")
        void createAccount_mappingContainsRegisterAndNotAssignmentAlternative() throws Exception {
            Method method = AuthController.class.getDeclaredMethod(
                    "createAccount", RegistrationForm.class, BindingResult.class);
            PostMapping mapping = method.getAnnotation(PostMapping.class);
            assertNotNull(mapping, "createAccount phải có annotation @PostMapping.");

            assertTrue(
                    Stream.of(mapping.value()).anyMatch("/register"::equals),
                    "Mapping hiện tại phải chứa /register.");
            assertFalse(
                    Stream.of(mapping.value()).anyMatch("/account/sign-up"::equals),
                    "Mapping hiện tại không chứa /account/sign-up.");
        }

        @Test
        @DisplayName("TC-AUTH-021 — Chặn đăng ký trùng email và báo lỗi ngay tại ô Email")
        @Tag("regression")
        void createAccount_duplicateEmail_returnsAlreadyRegisteredMessage() throws Exception {
            doThrow(new DuplicateKeyException("email already exists"))
                    .when(accountService)
                    .register(EMAIL, FULL_NAME, PASSWORD);

            MvcResult result = submitRegistration(EMAIL, FULL_NAME, PASSWORD, PASSWORD)
                    .andExpect(status().isOk())
                    .andExpect(view().name("auth/register"))
                    .andReturn();

            assertFieldError(result, "email", "Email này đã được đăng ký.");
            verify(accountService).register(EMAIL, FULL_NAME, PASSWORD);
        }
    }

    @Nested
    @DisplayName("Kiểm tra session cookie Remember-Me khi đăng nhập / đăng xuất")
    class RememberMeTests {

        @Test
        @DisplayName("TC-AUTH-022 — Trang Đăng nhập hiển thị hộp chọn Ghi nhớ đăng nhập")
        @Tag("smoke")
        void loginPage_rendersRememberMeCheckbox() throws Exception {
            mockMvc.perform(get("/login").locale(VIETNAMESE))
                    .andExpect(status().isOk())
                    .andExpect(view().name("auth/login"))
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"remember-me\"")));
        }

        @Test
        @DisplayName("TC-AUTH-022 — Chọn Ghi nhớ đăng nhập cấp cookie an toàn 14 ngày và tự giữ phiên mới")
        @Tag("smoke")
        void login_withRememberMe_issuesHttpOnlyCookieAndAuthenticatesNewSession() throws Exception {
            String encoded = passwordEncoder.encode(PASSWORD);
            when(accountService.loadUserByUsername(EMAIL)).thenAnswer(invocation ->
                    User.withUsername(EMAIL).password(encoded).roles("STUDENT").build());

            MvcResult loginResult = mockMvc.perform(post("/login")
                            .with(csrf())
                            .param("username", EMAIL)
                            .param("password", PASSWORD)
                            .param(SecurityConfig.REMEMBER_ME_PARAMETER, "true"))
                    .andExpect(status().isFound())
                    .andExpect(header().string("Location", "/home/index"))
                    .andExpect(cookie().exists(SecurityConfig.DEFAULT_REMEMBER_ME_COOKIE))
                    .andExpect(cookie().httpOnly(SecurityConfig.DEFAULT_REMEMBER_ME_COOKIE, true))
                    .andExpect(cookie().maxAge(
                            SecurityConfig.DEFAULT_REMEMBER_ME_COOKIE,
                            SecurityConfig.DEFAULT_REMEMBER_ME_VALIDITY_SECONDS))
                    .andReturn();

            Cookie rememberMeCookie = loginResult.getResponse().getCookie(SecurityConfig.DEFAULT_REMEMBER_ME_COOKIE);
            assertNotNull(rememberMeCookie);

            // New request without HttpSession, carrying only the remember-me cookie -> already signed in
            mockMvc.perform(get("/login").cookie(rememberMeCookie))
                    .andExpect(status().isFound())
                    .andExpect(header().string("Location", "/home/index"));
        }

        @Test
        @DisplayName("TC-AUTH-023 — Không cấp cookie ghi nhớ khi người dùng bỏ chọn Ghi nhớ đăng nhập")
        @Tag("regression")
        void login_withoutRememberMe_doesNotIssueCookie() throws Exception {
            String encoded = passwordEncoder.encode(PASSWORD);
            when(accountService.loadUserByUsername(EMAIL)).thenAnswer(invocation ->
                    User.withUsername(EMAIL).password(encoded).roles("STUDENT").build());

            mockMvc.perform(post("/login")
                            .with(csrf())
                            .param("username", EMAIL)
                            .param("password", PASSWORD))
                    .andExpect(status().isFound())
                    .andExpect(header().string("Location", "/home/index"))
                    .andExpect(cookie().doesNotExist(SecurityConfig.DEFAULT_REMEMBER_ME_COOKIE));
        }

        @Test
        @DisplayName("TC-AUTH-024 — Từ chối cookie Ghi nhớ đăng nhập bị chỉnh sửa hoặc giả mạo")
        @Tag("regression")
        void login_tamperedRememberMeCookie_isRejected() throws Exception {
            Cookie forged = new Cookie(SecurityConfig.DEFAULT_REMEMBER_ME_COOKIE, "forged-invalid-token");

            mockMvc.perform(get("/login").cookie(forged))
                    .andExpect(status().isOk())
                    .andExpect(view().name("auth/login"));
        }

        @Test
        @DisplayName("TC-AUTH-025 — Đăng xuất xóa sạch phiên làm việc hiện tại và cookie Ghi nhớ đăng nhập")
        @Tag("smoke")
        void logout_clearsSessionAndRememberMeCookie() throws Exception {
            mockMvc.perform(post("/logout").with(csrf()))
                    .andExpect(status().isFound())
                    .andExpect(header().string("Location", "/login?logout"))
                    .andExpect(cookie().maxAge("JSESSIONID", 0))
                    .andExpect(cookie().maxAge(SecurityConfig.DEFAULT_REMEMBER_ME_COOKIE, 0));
        }
    }

    @Nested
    @DisplayName("Kiểm tra luồng quên mật khẩu và đặt lại mật khẩu")
    class ForgotAndResetPasswordTests {

        @Test
        @DisplayName("TC-AUTH-026, TC-AUTH-027 — Gửi yêu cầu Quên mật khẩu hợp lệ và hiện thông báo trung tính chống dò tài khoản")
        @Tag("smoke")
        void forgotPassword_validEmail_requestsResetAndRedirects() throws Exception {
            mockMvc.perform(get("/forgot-password").locale(VIETNAMESE))
                    .andExpect(status().isOk())
                    .andExpect(view().name("auth/forgot-password"));

            mockMvc.perform(post("/forgot-password")
                            .locale(VIETNAMESE)
                            .with(csrf())
                            .param("email", EMAIL))
                    .andExpect(status().isFound())
                    .andExpect(header().string("Location", "/forgot-password"))
                    .andExpect(flash().attribute("resetRequested", true));

            verify(passwordResetService).requestReset(EMAIL);
        }

        @Test
        @DisplayName("TC-AUTH-028 — Chặn yêu cầu Quên mật khẩu khi email sai định dạng hoặc thiếu mã bảo mật (CSRF)")
        @Tag("regression")
        void forgotPassword_invalidEmailOrMissingCsrf_isRejected() throws Exception {
            mockMvc.perform(post("/forgot-password").param("email", EMAIL))
                    .andExpect(status().isForbidden());

            mockMvc.perform(post("/forgot-password")
                            .locale(VIETNAMESE)
                            .with(csrf())
                            .param("email", "not-an-email"))
                    .andExpect(status().isOk())
                    .andExpect(view().name("auth/forgot-password"))
                    .andExpect(model().attributeHasFieldErrors("forgotPasswordForm", "email"));

            verifyNoInteractions(passwordResetService);
        }

        @Test
        @DisplayName("TC-AUTH-029, TC-AUTH-030 — Mở trang Đặt lại mật khẩu kiểm tra liên kết còn hạn hay đã hết hạn")
        @Tag("smoke")
        void resetPasswordForm_validatesToken() throws Exception {
            when(passwordResetService.isTokenValid("good-token")).thenReturn(true);
            when(passwordResetService.isTokenValid("bad-token")).thenReturn(false);

            mockMvc.perform(get("/reset-password").param("token", "good-token").locale(VIETNAMESE))
                    .andExpect(status().isOk())
                    .andExpect(view().name("auth/reset-password"))
                    .andExpect(model().attribute("tokenValid", true))
                    .andExpect(model().attributeExists("resetPasswordForm"));

            mockMvc.perform(get("/reset-password").param("token", "bad-token").locale(VIETNAMESE))
                    .andExpect(status().isOk())
                    .andExpect(view().name("auth/reset-password"))
                    .andExpect(model().attribute("tokenValid", false));
        }

        @Test
        @DisplayName("TC-AUTH-029 — Đặt lại mật khẩu mới thành công và chuyển về trang Đăng nhập")
        @Tag("smoke")
        void resetPassword_validSubmit_redirectsToLogin() throws Exception {
            when(passwordResetService.resetPassword("good-token", "NewPass123!")).thenReturn(true);

            mockMvc.perform(post("/reset-password")
                            .locale(VIETNAMESE)
                            .with(csrf())
                            .param("token", "good-token")
                            .param("password", "NewPass123!")
                            .param("confirmPassword", "NewPass123!"))
                    .andExpect(status().isFound())
                    .andExpect(header().string("Location", "/login?passwordReset"));

            verify(passwordResetService).resetPassword("good-token", "NewPass123!");
        }

        @Test
        @DisplayName("TC-AUTH-030 — Từ chối đặt lại mật khẩu khi liên kết hết hạn hoặc mật khẩu nhập lại không khớp")
        @Tag("regression")
        void resetPassword_mismatchOrExpiredToken_rendersResetView() throws Exception {
            when(passwordResetService.isTokenValid("good-token")).thenReturn(true);
            mockMvc.perform(post("/reset-password")
                            .locale(VIETNAMESE)
                            .with(csrf())
                            .param("token", "good-token")
                            .param("password", "NewPass123!")
                            .param("confirmPassword", "Different123!"))
                    .andExpect(status().isOk())
                    .andExpect(view().name("auth/reset-password"))
                    .andExpect(model().attributeHasFieldErrors("resetPasswordForm", "confirmPassword"));

            when(passwordResetService.resetPassword("expired-token", "NewPass123!")).thenReturn(false);
            mockMvc.perform(post("/reset-password")
                            .locale(VIETNAMESE)
                            .with(csrf())
                            .param("token", "expired-token")
                            .param("password", "NewPass123!")
                            .param("confirmPassword", "NewPass123!"))
                    .andExpect(status().isOk())
                    .andExpect(view().name("auth/reset-password"))
                    .andExpect(model().attribute("tokenValid", false));
        }
    }
}
