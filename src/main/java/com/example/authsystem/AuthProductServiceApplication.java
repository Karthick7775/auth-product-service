package com.example.authsystem;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Entry point. The default in-memory UserDetailsService auto-configuration is excluded because
 * users are managed by {@code InMemoryUserStore} and authenticated via JWT, so Spring Boot's
 * generated "default user" password would be misleading noise.
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
@EnableScheduling
public class AuthProductServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuthProductServiceApplication.class, args);
    }
}
