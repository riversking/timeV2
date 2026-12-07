package com.rivers.moment;

import com.rivers.r2dbc.plus.annotation.EnableR2dbcPlusRepositories;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

@SpringBootApplication
@EnableDiscoveryClient
@EnableR2dbcPlusRepositories(basePackages = "com.rivers.moment.repository")
public class MomentApplication {

    public static void main(String[] args) {
        SpringApplication.run(MomentApplication.class, args);
    }

}
