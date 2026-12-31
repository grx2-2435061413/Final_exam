package com.adecosystem.common;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.springframework.web.servlet.HandlerInterceptor;

public class AdminPageInterceptor implements HandlerInterceptor {

    private final String loginPath;
    private final String role;
    private final LocalAuthService authService;
    private final AdminRememberMeService adminRememberMeService;

    public AdminPageInterceptor(String loginPath) {
        this(loginPath, null, null, null);
    }

    public AdminPageInterceptor(String loginPath, String role) {
        this(loginPath, role, null, null);
    }

    public AdminPageInterceptor(String loginPath, String role, LocalAuthService authService,
                                AdminRememberMeService adminRememberMeService) {
        this.loginPath = loginPath;
        this.role = role;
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
