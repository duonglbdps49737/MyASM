package poly.asmjav203.ui.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import poly.asmjav203.ui.base.BasePage;
import poly.asmjav203.ui.utils.WaitUtils;

/** Page Object for the login screen and post-registration destination. */
public final class LoginPage extends BasePage {
    private static final By HEADING = By.cssSelector("main h1");
    private static final By USERNAME = By.id("username");
    private static final By PASSWORD = By.id("password");
    private static final By REMEMBER_ME = By.id("remember-me");
    private static final By FORGOT_PASSWORD_LINK = By.cssSelector("a[href$='/forgot-password']");
    private static final By REGISTERED_NOTICE =
            By.cssSelector("form.auth-form [role='status'].alert-success");

    public LoginPage(WebDriver driver) {
        super(driver);
    }

    public LoginPage open() {
        openPath("/login");
        WaitUtils.visible(driver, HEADING);
        return this;
    }

    public boolean isLoginFormReady() {
        return WaitUtils.visible(driver, USERNAME).isDisplayed()
                && WaitUtils.visible(driver, PASSWORD).isDisplayed()
                && WaitUtils.visible(driver, REMEMBER_ME).isDisplayed()
                && WaitUtils.visible(driver, FORGOT_PASSWORD_LINK).isDisplayed();
    }

    public String getRegisteredNotice() {
        return readText(REGISTERED_NOTICE);
    }
}
