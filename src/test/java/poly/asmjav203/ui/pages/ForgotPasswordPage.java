package poly.asmjav203.ui.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import poly.asmjav203.ui.base.BasePage;
import poly.asmjav203.ui.utils.WaitUtils;

/** Page Object for the forgot-password request page. */
public final class ForgotPasswordPage extends BasePage {
    private static final By HEADING = By.cssSelector("main h1");
    private static final By EMAIL = By.id("forgot-email");
    private static final By SUBMIT_BUTTON = By.cssSelector("form[action$='/forgot-password'] button[type='submit']");
    private static final By STATUS_ALERT = By.cssSelector("form.auth-form [role='status'].alert-success");

    public ForgotPasswordPage(WebDriver driver) {
        super(driver);
    }

    public ForgotPasswordPage open() {
        openPath("/forgot-password");
        WaitUtils.visible(driver, HEADING);
        return this;
    }

    public ForgotPasswordPage submitEmail(String email) {
        replaceText(EMAIL, email);
        click(SUBMIT_BUTTON);
        WaitUtils.visible(driver, STATUS_ALERT);
        return this;
    }

    public String getStatusMessage() {
        return readText(STATUS_ALERT);
    }
}
