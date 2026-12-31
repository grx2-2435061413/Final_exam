package com.adecosystem.adhub;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.adecosystem.common.RememberMeService;

/**
 * AdHub 自己的 B 端保持登录 Cookie，复用公共的签名令牌实现。
 * Cookie 名称默认为 ADHUB_REMEMBER，令牌的 subject 使用 P:adminId / B:accountId。
 */
@Configuration
public class AdHubRememberConfig {

    @Bean
    public RememberMeService adHubRememberMeService(
            @Value("${app.adhub.remember-cookie:ADHUB_REMEMBER}") String cookieName,
            @Value("${app.adhub.remember-secret:ad-hub-local-remember-secret-change-me}") String secret,
            @Value("${app.adhub.remember-days:7}") int days) {
        return new RememberMeService(cookieName, secret, days);
    }
}
