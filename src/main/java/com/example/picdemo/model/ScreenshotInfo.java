package com.example.picdemo.model;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class ScreenshotInfo {
    private String fileName;
    private String siteName;
    private LocalDateTime captureTime;
    private String filePath;
}