package com.rivers.approval;

import com.rivers.r2dbc.plus.annotation.EnableR2dbcPlusRepositories;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableR2dbcPlusRepositories(basePackages = "com.rivers.approval.repository")
@EnableScheduling
public class ApprovalServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(ApprovalServerApplication.class, args);
    }

}
