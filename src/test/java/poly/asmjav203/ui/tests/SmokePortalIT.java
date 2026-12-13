package poly.asmjav203.ui.tests;

import org.testng.Assert;
import org.testng.annotations.Test;
import poly.asmjav203.ui.base.BaseTest;
import poly.asmjav203.ui.pages.ForgotPasswordPage;
import poly.asmjav203.ui.pages.HomePage;
import poly.asmjav203.ui.pages.LoginPage;
import poly.asmjav203.ui.pages.RegistrationPage;

/** Fast TestNG smoke checks verifying critical public and authentication entry points. */
public class SmokePortalIT extends BaseTest {

    @Test(
            groups = "smoke",
            description = "TC-SMOKE-001 - Trang chủ CareerPath hiển thị đúng tiêu đề và thương hiệu")
    public void tcSmoke001_homePageLoads_displaysCareerPathBrand() {
        HomePage homePage = page(HomePage::new).open();

        Assert.assertTrue(
                homePage.getPageTitle().contains("CareerPath"),
                "Tiêu đề trang chủ phải chứa CareerPath.");
        Assert.assertTrue(
                homePage.getBrandText().contains("CareerPath"),
                "Header phải hiển thị thương hiệu CareerPath.");
    }

    @Test(
            groups = "smoke",
            description = "TC-SMOKE-002 - Trang đăng nhập hiển thị đủ email, mật khẩu, remember-me và quên mật khẩu")
    public void tcSmoke002_loginPageLoads_showsAuthControls() {
        LoginPage loginPage = page(LoginPage::new).open();

        Assert.assertTrue(
                loginPage.isLoginFormReady(),
                "Form đăng nhập phải hiển thị đầy đủ email, mật khẩu, remember-me và liên kết quên mật khẩu.");
    }

    @Test(
            groups = "smoke",
            description = "TC-SMOKE-003 - Trang quên mật khẩu gửi yêu cầu và hiện thông báo xác nhận an toàn")
    public void tcSmoke003_forgotPasswordPage_submitsAndShowsGenericConfirmation() {
        ForgotPasswordPage forgotPage = page(ForgotPasswordPage::new)
                .open()
                .submitEmail("smoke.qa@example.test");

        Assert.assertFalse(
                forgotPage.getStatusMessage().isBlank(),
                "Trang quên mật khẩu phải hiển thị thông báo xác nhận sau khi gửi.");
    }

    @Test(
            groups = "smoke",
            description = "TC-SMOKE-004 - Trang đăng ký tải thành công và sẵn sàng nhập liệu")
    public void tcSmoke004_registerPageLoads_acceptsInput() {
        RegistrationPage registrationPage = page(RegistrationPage::new)
                .open()
                .enterFullName("Smoke QA");

        Assert.assertEquals(registrationPage.getFieldValue("fullName"), "Smoke QA");
    }
}
