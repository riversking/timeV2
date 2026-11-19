package com.rivers.batch;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;


@SpringBootApplication
@EnableDiscoveryClient
@MapperScan(basePackages = "com.rivers.batch.mapper")
@EnableFeignClients
@EnableScheduling
public class TimerBatchApplication {

   public static void main(String[] args) {
        SpringApplication.run(TimerBatchApplication.class, args);
    }
}
