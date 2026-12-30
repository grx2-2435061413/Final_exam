package com.adecosystem.common;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.web.servlet.HandlerInterceptor;

public class AdminPageInterceptor implements HandlerInterceptor {

    private final String loginPath;

    public AdminPageInterceptor(String loginPath) {
        this.loginPath = loginPath;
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
        String target = request.getContextPath() + loginPath + "?returnUrl=" + URLEncoder.encode(local, StandardCharsets.UTF_8);
        response.sendRedirect(target);
        return false;
    }
}
