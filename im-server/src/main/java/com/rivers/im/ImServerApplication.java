package com.rivers.im;

import com.rivers.r2dbc.plus.annotation.EnableR2dbcPlusRepositories;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@EnableR2dbcPlusRepositories(basePackages = "com.rivers.im.mapper")
public class ImServerApplication {

	public static void main(String[] args) {
		SpringApplication.run(ImServerApplication.class, args);
	}

}
