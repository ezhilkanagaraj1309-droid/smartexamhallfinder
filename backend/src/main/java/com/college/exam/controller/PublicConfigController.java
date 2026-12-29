package com.college.exam.controller;

import com.college.exam.config.AppProperties;
import com.college.exam.service.parser.OcrDocumentParser;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class PublicConfigController {

    private final AppProperties appProperties;
    private final OcrDocumentParser ocrDocumentParser;

    public PublicConfigController(AppProperties appProperties, OcrDocumentParser ocrDocumentParser) {
        this.appProperties = appProperties;
        this.ocrDocumentParser = ocrDocumentParser;
    }

    @GetMapping("/auth/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        Map<String, String> body = new LinkedHashMap<>();
        if (token != null) {
            body.put("token", token.getToken());
            body.put("headerName", token.getHeaderName());
        }
        return body;
    }

    @GetMapping("/public/config")
    public Map<String, Object> publicConfig() {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("collegeName", appProperties.getCollegeName());
        config.put("maxUploadSizeBytes", appProperties.getUpload().getMaxFileSizeBytes());
        config.put("ocrAvailable", ocrDocumentParser.isOcrAvailable());
        return config;
    }
}
