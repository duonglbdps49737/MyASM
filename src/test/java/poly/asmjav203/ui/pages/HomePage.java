package poly.asmjav203.ui.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import poly.asmjav203.ui.base.BasePage;
import poly.asmjav203.ui.utils.WaitUtils;

/** Page Object for the public CareerPath home page. */
public final class HomePage extends BasePage {
    private static final By BRAND = By.cssSelector("header a.brand");
    private static final By MAIN_HEADING = By.cssSelector("main h1");

    public HomePage(WebDriver driver) {
        super(driver);
    }

    public HomePage open() {
        openPath("/home/index");
        WaitUtils.visible(driver, MAIN_HEADING);
        return this;
    }

    public String getPageTitle() {
        return driver.getTitle();
    }

    public String getBrandText() {
        return readText(BRAND);
    }
}
