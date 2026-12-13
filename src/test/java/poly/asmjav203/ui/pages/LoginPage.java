package poly.asmjav203.ui.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import poly.asmjav203.ui.base.BasePage;

/** Destination Page Object used after successful registration. */
public final class LoginPage extends BasePage {
    private static final By REGISTERED_NOTICE =
            By.cssSelector("form.auth-form [role='status'].alert-success");

    public LoginPage(WebDriver driver) {
        super(driver);
    }

    public String getRegisteredNotice() {
        return readText(REGISTERED_NOTICE);
    }
}
