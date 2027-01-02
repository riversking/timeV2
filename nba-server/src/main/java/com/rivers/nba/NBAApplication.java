package com.rivers.nba;

import com.rivers.r2dbc.plus.annotation.EnableR2dbcPlusRepositories;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableR2dbcPlusRepositories(basePackages = "com.rivers.nba.repository")
@EnableDiscoveryClient
@EnableScheduling
public class NBAApplication {

    public static void main(String[] args) {
        SpringApplication.run(NBAApplication.class, args);
    }

}
