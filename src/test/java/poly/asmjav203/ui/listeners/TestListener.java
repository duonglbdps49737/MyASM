package poly.asmjav203.ui.listeners;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebDriverException;
import org.testng.ITestListener;
import org.testng.ITestResult;
import org.testng.Reporter;
import poly.asmjav203.ui.base.DriverFactory;

/** Saves and links a screenshot in the TestNG/Failsafe report when a test fails. */
public class TestListener implements ITestListener {
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");

    @Override
    public void onTestFailure(ITestResult result) {
        WebDriver driver = DriverFactory.getDriverOrNull();
        if (driver == null) {
            Reporter.log("Screenshot was not captured: no WebDriver was available.");
            return;
        }

        String className = result.getTestClass().getRealClass().getSimpleName();
        String methodName = result.getMethod().getMethodName();
        String fileName = safe(className) + "_" + safe(methodName) + "_"
                + TIMESTAMP.format(LocalDateTime.now()) + "_" + Thread.currentThread().getId() + ".png";
        Path reportDirectory = Paths.get("target", "failsafe-reports");
        Path screenshotsDirectory = reportDirectory.resolve("screenshots");

        try {
            Files.createDirectories(screenshotsDirectory);
            File temporaryScreenshot = ((TakesScreenshot) driver).getScreenshotAs(OutputType.FILE);
            Files.copy(temporaryScreenshot.toPath(), screenshotsDirectory.resolve(fileName),
                    StandardCopyOption.REPLACE_EXISTING);
            String relativePath = "screenshots/" + fileName;
            Reporter.log("<a href=\"" + relativePath + "\" target=\"_blank\">Open failure screenshot</a>");
        } catch (IOException | WebDriverException exception) {
            Reporter.log("Screenshot capture failed: " + exception.getMessage());
        }
    }

    private static String safe(String value) {
        return value.replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
