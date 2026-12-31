package com.adecosystem.common;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.springframework.web.servlet.HandlerInterceptor;

public class AdminAuthInterceptor implements HandlerInterceptor {

    private final LocalAuthService authService;
    private final AdminRememberMeService adminRememberMeService;

    public AdminAuthInterceptor() {
        this(null, null);
    }

    public AdminAuthInterceptor(LocalAuthService authService, AdminRememberMeService adminRememberMeService) {
        this.authService = authService;
        this.adminRememberMeService = adminRememberMeService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (Auth.adminId(request.getSession(false)) == null && authService != null && adminRememberMeService != null) {
            String adminId = adminRememberMeService.resolve(request);
            if (adminId != null) {
                Map<String, Object> admin = authService.findAdminById(adminId);
                if (admin != null) {
                    HttpSession session = request.getSession(true);
                    Auth.bindAdmin(session, String.valueOf(admin.get("admin_id")), "SITE_ADMIN", String.valueOf(admin.get("display_name")));
                }
            }
        }
        if (Auth.adminId(request.getSession(false)) != null) {
            return true;
        }
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"error\":\"请先登录管理后台\"}");
        return false;
    }
}
