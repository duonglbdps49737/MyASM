package poly.asmjav203.ui.base;

import java.util.Objects;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import poly.asmjav203.ui.utils.WaitUtils;

/** Shared browser actions and reads for page objects. It contains no test assertions. */
public abstract class BasePage {
    protected final WebDriver driver;

    protected BasePage(WebDriver driver) {
        this.driver = Objects.requireNonNull(driver, "driver must not be null");
    }

    protected final void openPath(String path) {
        String baseUrl = DriverFactory.getBaseUrl().replaceAll("/+$", "");
        driver.get(baseUrl + path);
    }

    protected final void click(By locator) {
        WaitUtils.clickable(driver, locator).click();
    }

    protected final void replaceText(By locator, String value) {
        WebElement input = WaitUtils.visible(driver, locator);
        input.clear();
        if (value != null && !value.isEmpty()) {
            input.sendKeys(value);
        }
    }

    protected final String readText(By locator) {
        return WaitUtils.visible(driver, locator).getText().trim();
    }

    public final String getCurrentUrl() {
        return driver.getCurrentUrl();
    }
}
