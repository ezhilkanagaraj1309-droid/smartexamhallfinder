package com.college.exam.controller;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Provides clean, bookmarkable routes alongside the existing .html pages
 * so refreshing or navigating directly always loads the right page.
 */
@Controller
public class PageController {

    @GetMapping(value = {"/", "/index.html"}, produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> landing() throws IOException {
        ClassPathResource res = new ClassPathResource("static/index.html");
        String html = new String(res.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore().mustRevalidate())
                .header("Pragma", "no-cache")
                .contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8))
                .body(html);
    }

    @GetMapping("/student")
    public String studentPortal() {
        return "forward:/student.html";
    }

    @GetMapping("/admin/login")
    public String adminLogin() {
        return "forward:/admin-login.html";
    }

    @GetMapping("/admin/dashboard")
    public String adminDashboard() {
        return "forward:/admin-dashboard.html";
    }

    @GetMapping("/admin/upload")
    public String adminUpload() {
        return "forward:/upload-exam.html";
    }

    @GetMapping("/admin/records")
    public String adminRecords() {
        return "forward:/view-records.html";
    }

    @GetMapping("/admin/history")
    public String adminHistory() {
        return "forward:/history.html";
    }
}
