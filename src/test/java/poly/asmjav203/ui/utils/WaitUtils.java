package poly.asmjav203.ui.utils;

import java.time.Duration;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

/** Shared explicit waits. No implicit wait or fixed sleep is used. */
public final class WaitUtils {
    private WaitUtils() {
    }

    public static WebElement visible(WebDriver driver, By locator) {
        return wait(driver).until(ExpectedConditions.refreshed(ExpectedConditions.visibilityOfElementLocated(locator)));
    }

    public static WebElement clickable(WebDriver driver, By locator) {
        return wait(driver).until(ExpectedConditions.refreshed(ExpectedConditions.elementToBeClickable(locator)));
    }

    public static void stale(WebDriver driver, WebElement element) {
        wait(driver).until(ExpectedConditions.stalenessOf(element));
    }

    public static boolean urlContains(WebDriver driver, String fragment) {
        return wait(driver).until(ExpectedConditions.urlContains(fragment));
    }

    private static WebDriverWait wait(WebDriver driver) {
        long seconds = ConfigReader.getLong("waitTimeoutSeconds", 10);
        return new WebDriverWait(driver, Duration.ofSeconds(seconds));
    }
}
