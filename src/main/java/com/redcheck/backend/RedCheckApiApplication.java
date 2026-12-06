package com.redcheck.backend;

import com.redcheck.backend.config.AppTimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableAsync
public class RedCheckApiApplication {

	public static void main(String[] args) {
		// Before anything reads the clock: see AppTimeZone.
		AppTimeZone.apply();
		SpringApplication.run(RedCheckApiApplication.class, args);
	}

}
