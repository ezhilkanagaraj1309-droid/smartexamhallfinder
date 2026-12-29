package com.college.exam;

import com.college.exam.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(AppProperties.class)
public class ExamSeatFinderApplication {

    public static void main(String[] args) {
        SpringApplication.run(ExamSeatFinderApplication.class, args);
    }
}
