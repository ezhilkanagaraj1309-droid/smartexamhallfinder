package com.college.exam.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

@Configuration
public class StaticResourceConfig implements WebMvcConfigurer {

    private final AppProperties appProperties;

    public StaticResourceConfig(AppProperties appProperties) {
        this.appProperties = appProperties;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path externalDir = Paths.get(appProperties.getFrontendDir()).toAbsolutePath().normalize();
        if (Files.isDirectory(externalDir) && Files.exists(externalDir.resolve("index.html"))) {
            String location = externalDir.toUri().toString();
            if (!location.endsWith("/")) {
                location = location + "/";
            }
            registry.addResourceHandler("/**")
                    .addResourceLocations(location, "classpath:/static/")
                    .setCachePeriod(0);
        } else {
            registry.addResourceHandler("/**")
                    .addResourceLocations("classpath:/static/")
                    .setCachePeriod(0);
        }
    }
}
