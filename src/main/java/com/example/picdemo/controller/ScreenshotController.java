package com.example.picdemo.controller;

import com.example.picdemo.model.ScreenshotInfo;
import com.example.picdemo.service.ScreenshotService;
import io.minio.GetObjectArgs;
import io.minio.ListObjectsArgs;
import io.minio.MinioClient;
import io.minio.Result;
import io.minio.errors.MinioException;
import io.minio.messages.Item;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Controller
@RequiredArgsConstructor
public class ScreenshotController {

    private final ScreenshotService screenshotService;

    private final MinioClient minioClient;

    @Value("${minio.bucket:screenshots}")
    private String bucketName;

    @GetMapping("/")
    public String index() {
        return "index"; // 返回主页面模板
    }

    @PostMapping("/capture")
    @ResponseBody
    public String capture(@RequestParam String url) {
        try {
            String fileName = screenshotService.captureFullPageScreenshot(url);
            return fileName; // 返回文件名
        } catch (Exception e) {
            e.printStackTrace();
            return "Error: " + e.getMessage();
        }
    }

    @GetMapping("/screenshots")
    @ResponseBody
    public List<ScreenshotInfo> getScreenshots() {
        List<ScreenshotInfo> screenshots = new ArrayList<>();

        try {
            Iterable<Result<Item>> results = minioClient.listObjects(
                    ListObjectsArgs.builder()
                            .bucket(bucketName)
                            .build()
            );

            for (Result<Item> result : results) {
                Item item = result.get();
                String fileName = item.objectName();

                if (fileName.toLowerCase().endsWith(".png")) {
                    String siteName = extractSiteName(fileName);
                    // 将UTC时间转换为本地时间
                    Instant instant = item.lastModified().toInstant();
                    LocalDateTime captureTime = LocalDateTime.ofInstant(instant, ZoneId.systemDefault());

                    ScreenshotInfo info = new ScreenshotInfo();
                    info.setFileName(fileName);
                    info.setSiteName(siteName);
                    info.setCaptureTime(captureTime);
                    info.setFilePath("/screenshots/" + fileName); // 使用映射路径

                    screenshots.add(info);
                }
            }

            // 按时间倒序排列
            screenshots.sort((a, b) -> b.getCaptureTime().compareTo(a.getCaptureTime()));

        } catch (Exception e) {
            e.printStackTrace();
        }

        return screenshots;
    }

    @GetMapping("/screenshots/{fileName}")
    @ResponseBody
    public void getScreenshot(@PathVariable String fileName, HttpServletResponse response) {
        try {
            // 设置响应头
            response.setContentType("image/png");

            // 从MinIO获取图片并写入响应
            minioClient.getObject(
                    GetObjectArgs.builder()
                            .bucket(bucketName)
                            .object(fileName)
                            .build()
            ).transferTo(response.getOutputStream());

        } catch (Exception e) {
            e.printStackTrace();
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        }
    }

    @DeleteMapping("/screenshots/{fileName}")
    @ResponseBody
    public String deleteScreenshot(@PathVariable String fileName) {
        try {
            minioClient.removeObject(
                    io.minio.RemoveObjectArgs.builder()
                            .bucket(bucketName)
                            .object(fileName)
                            .build()
            );
            return "success";
        } catch (Exception e) {
            e.printStackTrace();
            return "Error: " + e.getMessage();
        }
    }

    private String extractSiteName(String fileName) {
        // 提取文件名中的站点名称部分
        String nameWithoutExt = fileName.substring(0, fileName.lastIndexOf('.'));
        int underscoreIndex = nameWithoutExt.indexOf('_');
        if (underscoreIndex > 0) {
            return nameWithoutExt.substring(0, underscoreIndex).replace("_", ".");
        }
        return nameWithoutExt;
    }
}