package com.adecosystem.adhub;

import java.nio.charset.StandardCharsets;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.web.servlet.HandlerInterceptor;

/**
 * /api/admin/** 的登录拦截：先从 ADHUB_REMEMBER 恢复，再判断是否有后台登录态。
 */
public class AdHubApiAuthInterceptor implements HandlerInterceptor {

    private final AdHubAuthService authService;

    public AdHubApiAuthInterceptor(AdHubAuthService authService) {
        this.authService = authService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (authService.restore(request) != null) {
            return true;
        }
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"error\":\"请先登录择点广告\"}");
        return false;
    }
}
