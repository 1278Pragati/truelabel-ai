package com.truelabelai.truelabel_ai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class TruelabelAiApplication {

	public static void main(String[] args) {
		SpringApplication.run(TruelabelAiApplication.class, args);
	}

}
