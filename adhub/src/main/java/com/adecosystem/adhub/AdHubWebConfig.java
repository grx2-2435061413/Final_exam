package com.adecosystem.adhub;

import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class AdHubWebConfig implements WebMvcConfigurer {

    private final JdbcTemplate jdbc;
    private final AdHubAuthService authService;

    public AdHubWebConfig(JdbcTemplate jdbc, AdHubAuthService authService) {
        this.jdbc = jdbc;
        this.authService = authService;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AdHubLoginGuardInterceptor(authService))
                .addPathPatterns("/", "/index.html");
        registry.addInterceptor(new AdHubApiAuthInterceptor(authService))
                .addPathPatterns("/api/admin/**")
                .excludePathPatterns("/api/admin/login");
        registry.addInterceptor(new AdHubPageAuthInterceptor(authService, AdHubAuthService.ROLE_ADMIN))
                .addPathPatterns("/system.html");
        registry.addInterceptor(new AdHubPageAuthInterceptor(authService, AdHubAuthService.ROLE_ADVERTISER))
                .addPathPatterns("/advertiser.html");
        registry.addInterceptor(new AdHubPageAuthInterceptor(authService, AdHubAuthService.ROLE_PUBLISHER))
                .addPathPatterns("/publisher.html");
        registry.addInterceptor(new OpenApiAuthInterceptor(jdbc))
                .addPathPatterns("/openapi/**");
    }
}
