package com.adecosystem.shop;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.adecosystem.common.AdminAuthInterceptor;
import com.adecosystem.common.AdminPageInterceptor;
import com.adecosystem.common.AdHubClient;
import com.adecosystem.common.PageAuthInterceptor;
import com.adecosystem.common.PassportClient;
import com.adecosystem.common.UserAuthInterceptor;

@Configuration
public class ShopWebConfig implements WebMvcConfigurer {

    @Bean
    public PassportClient passportClient(RestTemplate restTemplate,
                                         @Value("${app.passport.base-url}") String baseUrl,
                                         @Value("${app.passport.client-id}") String clientId,
                                         @Value("${app.passport.client-secret}") String clientSecret) {
        return new PassportClient(restTemplate, baseUrl, clientId, clientSecret);
    }

    @Bean
    public AdHubClient adHubClient(RestTemplate restTemplate,
                                   @Value("${app.adhub.base-url}") String baseUrl,
                                   @Value("${app.adhub.app-id}") String appId,
                                   @Value("${app.adhub.app-secret}") String appSecret) {
        return new AdHubClient(restTemplate, baseUrl, appId, appSecret);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new UserAuthInterceptor())
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/admin/**");
        registry.addInterceptor(new AdminAuthInterceptor())
                .addPathPatterns("/api/admin/**")
                .excludePathPatterns("/api/admin/login");
        registry.addInterceptor(new PageAuthInterceptor("/login"))
                .addPathPatterns("/", "/index.html", "/product.html", "/orders.html");
        registry.addInterceptor(new AdminPageInterceptor("/admin-login.html"))
                .addPathPatterns("/admin.html");
    }
}
