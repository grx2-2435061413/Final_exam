package com.adecosystem.adhub;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.web.servlet.HandlerInterceptor;

/**
 * B 端页面拦截：未登录跳登录页，身份不符跳回本人对应首页，并禁止页面被缓存。
 */
public class AdHubPageAuthInterceptor implements HandlerInterceptor {

    private final AdHubAuthService authService;
    private final String requiredRole;

    public AdHubPageAuthInterceptor(AdHubAuthService authService, String requiredRole) {
        this.authService = authService;
        this.requiredRole = requiredRole;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
        response.setHeader("Pragma", "no-cache");
        response.setDateHeader("Expires", 0);

        String role = authService.restore(request);
        if (role == null) {
            String query = authService.roleQuery(requiredRole);
            String target = "index.html" + (query.isEmpty() ? "" : "?role=" + query);
            response.sendRedirect(request.getContextPath() + "/" + target);
            return false;
        }
        if (requiredRole != null && !requiredRole.equals(role)) {
            response.sendRedirect(request.getContextPath() + "/" + authService.homeForRole(role));
            return false;
        }
        return true;
    }
}
