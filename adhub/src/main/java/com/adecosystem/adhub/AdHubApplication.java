package com.adecosystem.adhub;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;

@SpringBootApplication(scanBasePackages = "com.adecosystem")
public class AdHubApplication extends SpringBootServletInitializer {

    public static void main(String[] args) {
        SpringApplication.run(AdHubApplication.class, args);
    }

    @Override
    protected SpringApplicationBuilder configure(SpringApplicationBuilder application) {
        return application.sources(AdHubApplication.class);
    }
}
