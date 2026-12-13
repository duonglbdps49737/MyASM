package poly.asmjav203.ui.base;

import java.time.Duration;
import java.util.Locale;
import poly.asmjav203.ui.utils.ConfigReader;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;

/** Creates one browser session per TestNG worker thread. Selenium Manager resolves ChromeDriver. */
public final class DriverFactory {
    private static final ThreadLocal<WebDriver> DRIVER = new ThreadLocal<>();

    private DriverFactory() {
    }

    public static WebDriver createDriver() {
        if (DRIVER.get() != null) {
            throw new IllegalStateException("This thread already owns a WebDriver session.");
        }

        String browser = ConfigReader.get("browser", "chrome").toLowerCase(Locale.ROOT);
        if (!"chrome".equals(browser)) {
            throw new IllegalArgumentException("Unsupported browser '" + browser + "'. This framework currently supports Chrome.");
        }

        ChromeOptions options = new ChromeOptions();
        options.addArguments("--window-size=1920,1080");
        if (ConfigReader.getBoolean("headless", false)) {
            options.addArguments("--headless=new", "--no-sandbox", "--disable-dev-shm-usage");
        }

        WebDriver driver = new ChromeDriver(options);
        DRIVER.set(driver);
        driver.manage().timeouts().pageLoadTimeout(Duration.ofSeconds(30));
        return driver;
    }

    public static WebDriver getDriver() {
        WebDriver driver = DRIVER.get();
        if (driver == null) {
            throw new IllegalStateException("No WebDriver is attached to this thread. Call createDriver() first.");
        }
        return driver;
    }

    public static WebDriver getDriverOrNull() {
        return DRIVER.get();
    }

    public static String getBaseUrl() {
        return ConfigReader.get("baseUrl", "http://localhost:8080");
    }

    public static void quitDriver() {
        WebDriver driver = DRIVER.get();
        try {
            if (driver != null) {
                driver.quit();
            }
        } finally {
            DRIVER.remove();
        }
    }
}
