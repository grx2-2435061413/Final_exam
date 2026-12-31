package com.adecosystem.common;

import java.nio.charset.StandardCharsets;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.springframework.web.servlet.HandlerInterceptor;

public class UserAuthInterceptor implements HandlerInterceptor {

    private final LocalAuthService authService;
    private final RememberMeService rememberMeService;

    public UserAuthInterceptor(LocalAuthService authService, RememberMeService rememberMeService) {
        this.authService = authService;
        this.rememberMeService = rememberMeService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (Auth.uid(request.getSession(false)) == null) {
            restoreRememberedUser(request);
        }
        if (Auth.uid(request.getSession(false)) != null) {
            return true;
        }
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"error\":\"请先登录\"}");
        return false;
    }

    private void restoreRememberedUser(HttpServletRequest request) {
        String phone = rememberMeService.resolve(request);
        if (phone == null) {
            return;
        }
        SiteUser user = authService.findByPhone(phone);
        if (user == null) {
            return;
        }
        HttpSession session = request.getSession(true);
        Auth.bindUser(session, user.phone(), user.username(), user.nickname(), user.userId());
    }
}
