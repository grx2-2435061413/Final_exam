package com.adecosystem.common;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.web.servlet.HandlerInterceptor;

public class AdminPageInterceptor implements HandlerInterceptor {

    private final String loginPath;
    private final String role;

    public AdminPageInterceptor(String loginPath) {
        this(loginPath, null);
    }

    public AdminPageInterceptor(String loginPath, String role) {
        this.loginPath = loginPath;
        this.role = role;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (Auth.adminId(request.getSession(false)) != null) {
            return true;
        }
        String local = request.getRequestURI().substring(request.getContextPath().length());
        if (request.getQueryString() != null && !request.getQueryString().isEmpty()) {
            local += "?" + request.getQueryString();
        }
        String query = "?returnUrl=" + URLEncoder.encode(local, StandardCharsets.UTF_8);
        if (role != null && !role.isBlank()) {
            query = "?role=" + URLEncoder.encode(role, StandardCharsets.UTF_8) + "&returnUrl=" + URLEncoder.encode(local, StandardCharsets.UTF_8);
        }
        response.sendRedirect(request.getContextPath() + loginPath + query);
        return false;
    }
}
