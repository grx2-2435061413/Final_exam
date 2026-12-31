package com.adecosystem.adhub;

import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.adecosystem.common.AdminAuthInterceptor;
import com.adecosystem.common.AdminPageInterceptor;

@Configuration
public class AdHubWebConfig implements WebMvcConfigurer {

    private final JdbcTemplate jdbc;

    public AdHubWebConfig(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AdminAuthInterceptor())
                .addPathPatterns("/api/admin/**")
                .excludePathPatterns("/api/admin/login");
        registry.addInterceptor(new OpenApiAuthInterceptor(jdbc))
                .addPathPatterns("/openapi/**");
        registry.addInterceptor(new AdminPageInterceptor("/index.html"))
                .addPathPatterns("/system.html", "/advertiser.html", "/publisher.html");
    }
}
