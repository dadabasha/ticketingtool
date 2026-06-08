package com.dada.hrm;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class HrmApplication {

	public static void main(String[] args) {
		// This is the starting point of the whole Spring Boot application.
		// When you run "mvn spring-boot:run", Java starts from this main method.
		SpringApplication.run(HrmApplication.class, args);
	}

}
