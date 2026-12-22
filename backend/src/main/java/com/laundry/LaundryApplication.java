package com.laundry;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the laundry marketplace backend.
 *
 * <p>The class sits in the root package {@code com.laundry}. Spring Boot scans this
 * package and everything below it, and Spring Modulith treats every direct
 * sub-package ({@code identity}, {@code custody}, {@code money}, ...) as one module.
 */
@SpringBootApplication
public class LaundryApplication {

    public static void main(String[] args) {
        SpringApplication.run(LaundryApplication.class, args);
    }
}
