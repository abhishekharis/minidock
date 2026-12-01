package com.coolstuff.minidock.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Spring Boot entry point. Needed so the {@code bootJar} task has a main class to resolve;
 * REST endpoints and domain wiring land in later tasks.
 */
@SpringBootApplication
public class Application {

    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }
}
