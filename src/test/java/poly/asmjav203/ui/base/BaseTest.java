package poly.asmjav203.ui.base;

import java.util.function.Function;
import org.openqa.selenium.WebDriver;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;

/** Starts a fresh browser for each test and always closes it afterward. */
public abstract class BaseTest {
    @BeforeMethod(alwaysRun = true)
    public void openBrowser() {
        WebDriver driver = DriverFactory.createDriver();
        driver.get(DriverFactory.getBaseUrl());
    }

    @AfterMethod(alwaysRun = true)
    public void closeBrowser() {
        DriverFactory.quitDriver();
    }

    protected final <T> T page(Function<WebDriver, T> pageFactory) {
        return pageFactory.apply(DriverFactory.getDriver());
    }
}
