package com.rivers.ai;

import com.rivers.r2dbc.plus.annotation.EnableR2dbcPlusRepositories;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@EnableR2dbcPlusRepositories(basePackages = "com.rivers.ai.repository")
public class AiServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiServerApplication.class, args);
    }
}