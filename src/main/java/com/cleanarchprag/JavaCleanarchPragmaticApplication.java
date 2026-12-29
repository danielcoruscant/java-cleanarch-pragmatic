package com.cleanarchprag;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@EnableFeignClients
@SpringBootApplication
public class JavaCleanarchPragmaticApplication {

	public static void main(String[] args) {
		SpringApplication.run(JavaCleanarchPragmaticApplication.class, args);
	}

}
