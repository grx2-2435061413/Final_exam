package com.adecosystem.adhub;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 登录页防护：已登录（会话或保持登录 Cookie）直接回对应首页；
 * 同时使用 no-store，避免浏览器返回时显示可用的登录表单。
 */
public class AdHubLoginGuardInterceptor implements HandlerInterceptor {

    private final AdHubAuthService authService;

    public AdHubLoginGuardInterceptor(AdHubAuthService authService) {
        this.authService = authService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
        response.setHeader("Pragma", "no-cache");
        response.setDateHeader("Expires", 0);

        String role = authService.restore(request);
        if (role != null) {
            response.sendRedirect(request.getContextPath() + "/" + authService.homeForRole(role));
            return false;
        }
        return true;
    }
}
