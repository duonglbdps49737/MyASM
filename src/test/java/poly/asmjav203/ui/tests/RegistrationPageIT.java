package poly.asmjav203.ui.tests;

import org.testng.Assert;
import org.testng.annotations.Test;
import poly.asmjav203.ui.base.BaseTest;
import poly.asmjav203.ui.pages.RegistrationPage;

public class RegistrationPageIT extends BaseTest {
    @Test(
            groups = "regression",
            description = "TC-AUTH-012 — Báo lỗi trên trình duyệt Chrome khi mật khẩu nhập lại không khớp")
    public void tcAuth012_passwordConfirmationMismatch_showsFieldError() {
        RegistrationPage registrationPage = page(RegistrationPage::new)
                .open()
                .enterFullName("QA Student")
                .enterEmail("qa.validation@example.test")
                .enterPassword("QaPass123!")
                .enterPasswordConfirmation("QaPass124!")
                .submitForValidation();

        String actualMessage = registrationPage.getFieldErrorMessage("confirmPassword");
        Assert.assertEquals(
                actualMessage,
                "Mật khẩu nhập lại chưa khớp.",
                "TC-AUTH-012 phải hiển thị lỗi dưới ô xác nhận mật khẩu.");
    }
}
