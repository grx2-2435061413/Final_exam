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
import com.adecosystem.common.LocalAuthService;
import com.adecosystem.common.PageAuthInterceptor;
import com.adecosystem.common.RememberMeService;
import com.adecosystem.common.UserAuthInterceptor;

@Configuration
public class ShopWebConfig implements WebMvcConfigurer {

    private final LocalAuthService localAuthService;
    private final RememberMeService rememberMeService;

    public ShopWebConfig(LocalAuthService localAuthService, RememberMeService rememberMeService) {
        this.localAuthService = localAuthService;
        this.rememberMeService = rememberMeService;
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
        registry.addInterceptor(new UserAuthInterceptor(localAuthService, rememberMeService))
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/auth/**", "/api/admin/**");
        registry.addInterceptor(new AdminAuthInterceptor())
                .addPathPatterns("/api/admin/**");
        registry.addInterceptor(new PageAuthInterceptor("/login.html", localAuthService, rememberMeService))
                .addPathPatterns("/", "/index.html", "/product.html", "/cart.html", "/orders.html", "/order.html");
        registry.addInterceptor(new AdminPageInterceptor("/login.html", "admin"))
                .addPathPatterns("/admin.html");
    }
}
