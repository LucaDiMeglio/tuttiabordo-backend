package com.example.tuttiabordo.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Entry point del backend Java Spring Boot per TuttiABordo (trasporto universitario UNISA).
 */
@SpringBootApplication
@EnableScheduling
public class TuttiABordoBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(TuttiABordoBackendApplication.class, args);
    }
}
