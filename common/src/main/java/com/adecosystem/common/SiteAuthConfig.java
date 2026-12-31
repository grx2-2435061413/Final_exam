package com.adecosystem.common;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(prefix = "app.site-auth", name = "enabled", havingValue = "true")
public class SiteAuthConfig {

    @Bean
    public RememberMeService rememberMeService(
            @Value("${app.site-auth.remember-cookie:REMEMBER_ME}") String cookieName,
            @Value("${app.site-auth.remember-secret:local-demo-remember-secret-change-me}") String secret,
            @Value("${app.site-auth.remember-days:7}") int days) {
        return new RememberMeService(cookieName, secret, days);
    }

    @Bean
    public AdminRememberMeService adminRememberMeService(
            @Value("${app.site-auth.admin-remember-cookie:ADMIN_REMEMBER_ME}") String cookieName,
            @Value("${app.site-auth.admin-remember-secret:local-demo-admin-remember-secret-change-me}") String secret,
            @Value("${app.site-auth.admin-remember-days:7}") int days) {
        return new AdminRememberMeService(cookieName, secret, days);
    }
}
