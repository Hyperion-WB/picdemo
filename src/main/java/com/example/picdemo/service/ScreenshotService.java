package com.example.picdemo.service;

import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.errors.MinioException;
import lombok.extern.slf4j.Slf4j;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;

@Slf4j
@Service
public class ScreenshotService {

    @Autowired
    private MinioClient minioClient;

    @Value("${minio.bucket:screenshots}")
    private String bucketName;

    public String captureFullPageScreenshot(String url) {
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--headless=new");
        options.addArguments("--no-sandbox");
        options.addArguments("--disable-dev-shm-usage");
        options.addArguments("--disable-gpu");
        options.addArguments("--remote-allow-origins=*");
        // 设置高分辨率以获得更好的截图质量
        options.addArguments("--window-size=1920,1080");

        WebDriver driver = null;
        try {
            driver = new ChromeDriver(options);
            driver.get(url);

            // 等待页面加载
            Thread.sleep(3000);

            // 获取完整的页面尺寸
            JavascriptExecutor js = (JavascriptExecutor) driver;
            long pageWidth = (Long) js.executeScript("return Math.max(document.body.scrollWidth, document.body.offsetWidth, document.documentElement.clientWidth, document.documentElement.scrollWidth, document.documentElement.offsetWidth);");
            long pageHeight = (Long) js.executeScript("return Math.max(document.body.scrollHeight, document.body.offsetHeight, document.documentElement.clientHeight, document.documentElement.scrollHeight, document.documentElement.offsetHeight);");

            // 设置浏览器窗口大小为完整页面大小
            Dimension originalSize = driver.manage().window().getSize();
            driver.manage().window().setSize(new Dimension((int) pageWidth, (int) Math.min(pageHeight, 32767))); // 限制高度以避免问题

            // 等待尺寸调整完成
            Thread.sleep(1000);

            // 获取完整页面截图
            byte[] screenshotBytes = ((TakesScreenshot) driver).getScreenshotAs(OutputType.BYTES);
            BufferedImage screenshot = ImageIO.read(new ByteArrayInputStream(screenshotBytes));

            // 上传到MinIO
            String fileName = generateFileName(url);
            uploadImageToMinIO(screenshot, fileName);

            return fileName;

        } catch (Exception e) {
            log.error("截图失败: ", e);
            throw new RuntimeException("截图失败: " + e.getMessage());
        } finally {
            if (driver != null) {
                driver.quit();
            }
        }
    }

    private void uploadImageToMinIO(BufferedImage image, String fileName) throws IOException, NoSuchAlgorithmException, InvalidKeyException, MinioException {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", baos);
            byte[] imageBytes = baos.toByteArray();

            PutObjectArgs putObjectArgs = PutObjectArgs.builder()
                    .bucket(bucketName)
                    .object(fileName)
                    .stream(new ByteArrayInputStream(imageBytes), imageBytes.length, -1)
                    .contentType("image/png")
                    .build();

            minioClient.putObject(putObjectArgs);
        }
    }

    private String generateFileName(String url) {
        String domain = url.replaceAll("https?://", "").replaceAll("[^a-zA-Z0-9.-]", "_");
        String timestamp = LocalDate.now().toString().replace("-", "");
        return domain + "_" + System.currentTimeMillis() + ".png";
    }
}