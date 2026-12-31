package com.adecosystem.common;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 登录/注册/找回密码等入口页的防护：
 * 已登录用户按下浏览器返回键回到这些页面时，不允许停留在登录表单上；
 * 同时给入口页加上 no-store，避免浏览器从缓存直接恢复旧页面。
 */
public class AuthEntryInterceptor implements HandlerInterceptor {

    private final LocalAuthService authService;
    private final RememberMeService rememberMeService;
    private final AdminRememberMeService adminRememberMeService;

    public AuthEntryInterceptor(LocalAuthService authService,
                                RememberMeService rememberMeService,
                                AdminRememberMeService adminRememberMeService) {
        this.authService = authService;
        this.rememberMeService = rememberMeService;
        this.adminRememberMeService = adminRememberMeService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
        response.setHeader("Pragma", "no-cache");
        response.setDateHeader("Expires", 0);

        HttpSession session = request.getSession(false);
        if (Auth.adminId(session) != null) {
            response.sendRedirect(request.getContextPath() + "/admin.html");
            return false;
        }
        if (Auth.uid(session) != null) {
            response.sendRedirect(request.getContextPath() + "/index.html");
            return false;
        }

        String adminId = adminRememberMeService.resolve(request);
        if (adminId != null) {
            java.util.Map<String, Object> admin = authService.findAdminById(adminId);
            if (admin != null) {
                HttpSession newSession = request.getSession(true);
                Auth.bindAdmin(newSession, String.valueOf(admin.get("admin_id")), "SITE_ADMIN", String.valueOf(admin.get("display_name")));
                response.sendRedirect(request.getContextPath() + "/admin.html");
                return false;
            }
        }

        String phone = rememberMeService.resolve(request);
        if (phone != null) {
            SiteUser user = authService.findByPhone(phone);
            if (user != null) {
                HttpSession newSession = request.getSession(true);
                Auth.bindUser(newSession, user.phone(), user.username(), user.nickname(), user.userId());
                response.sendRedirect(request.getContextPath() + "/index.html");
                return false;
            }
        }
        return true;
    }
}
