package poly.asmjav203.ui.pages;

import java.util.Map;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import poly.asmjav203.ui.base.BasePage;
import poly.asmjav203.ui.utils.WaitUtils;

/** Page Object for the account registration screen. */
public final class RegistrationPage extends BasePage {
    private static final By HEADING = By.cssSelector("main h1");
    private static final By FULL_NAME = By.id("fullName");
    private static final By EMAIL = By.id("email");
    private static final By PASSWORD = By.id("password");
    private static final By CONFIRM_PASSWORD = By.id("confirmPassword");
    private static final By SUBMIT_BUTTON = By.cssSelector("form[action$='/register'] button[type='submit']");
    private static final By FORM_ALERT = By.cssSelector("form.auth-form [role='alert']");

    private static final Map<String, By> INPUTS = Map.of(
            "fullName", FULL_NAME,
            "email", EMAIL,
            "password", PASSWORD,
            "confirmPassword", CONFIRM_PASSWORD);

    private static final Map<String, By> FIELD_ERRORS = Map.of(
            "fullName", By.cssSelector("#fullName ~ .invalid-feedback"),
            "email", By.cssSelector("#email ~ .invalid-feedback"),
            "password", By.cssSelector("#password ~ .invalid-feedback"),
            "confirmPassword", By.cssSelector("#confirmPassword ~ .invalid-feedback"));

    public RegistrationPage(WebDriver driver) {
        super(driver);
    }

    public RegistrationPage open() {
        openPath("/register");
        WaitUtils.visible(driver, HEADING);
        return this;
    }

    public RegistrationPage enterFullName(String fullName) {
        replaceText(FULL_NAME, fullName);
        return this;
    }

    public RegistrationPage enterEmail(String email) {
        replaceText(EMAIL, email);
        return this;
    }

    public RegistrationPage enterPassword(String password) {
        replaceText(PASSWORD, password);
        return this;
    }

    public RegistrationPage enterPasswordConfirmation(String confirmation) {
        replaceText(CONFIRM_PASSWORD, confirmation);
        return this;
    }

    /** Fills and submits a valid registration, then returns the destination page object. */
    public LoginPage registerAs(String fullName, String email, String password, String confirmation) {
        enterFullName(fullName);
        enterEmail(email);
        enterPassword(password);
        enterPasswordConfirmation(confirmation);
        click(SUBMIT_BUTTON);
        WaitUtils.urlContains(driver, "/login?registered");
        return new LoginPage(driver);
    }

    /** Submits the current form and waits for the server-rendered validation page to reload. */
    public RegistrationPage submitForValidation() {
        WebElement previousHeading = WaitUtils.visible(driver, HEADING);
        click(SUBMIT_BUTTON);
        WaitUtils.stale(driver, previousHeading);
        WaitUtils.visible(driver, HEADING);
        return this;
    }

    public String getFieldErrorMessage(String fieldId) {
        By locator = FIELD_ERRORS.get(fieldId);
        if (locator == null) {
            throw new IllegalArgumentException("Unknown registration field: " + fieldId);
        }
        return readText(locator);
    }

    public String getFormAlertMessage() {
        return readText(FORM_ALERT);
    }

    public boolean isFieldValueMissing(String fieldId) {
        return readValidityProperty(fieldId, "valueMissing");
    }

    public boolean isEmailFormatInvalid() {
        WebElement email = WaitUtils.visible(driver, EMAIL);
        Object result = ((JavascriptExecutor) driver).executeScript(
                "return arguments[0].validity.typeMismatch;", email);
        return Boolean.TRUE.equals(result);
    }

    public String getFieldValue(String fieldId) {
        By locator = INPUTS.get(fieldId);
        if (locator == null) {
            throw new IllegalArgumentException("Unknown registration field: " + fieldId);
        }
        return WaitUtils.visible(driver, locator).getDomProperty("value");
    }

    private boolean readValidityProperty(String fieldId, String property) {
        By locator = INPUTS.get(fieldId);
        if (locator == null) {
            throw new IllegalArgumentException("Unknown registration field: " + fieldId);
        }
        WebElement input = WaitUtils.visible(driver, locator);
        Object result = ((JavascriptExecutor) driver).executeScript(
                "return arguments[0].validity." + property + ";", input);
        return Boolean.TRUE.equals(result);
    }
}
