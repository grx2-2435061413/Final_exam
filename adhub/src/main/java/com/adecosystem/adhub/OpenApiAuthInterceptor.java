package com.adecosystem.adhub;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.servlet.HandlerInterceptor;

public class OpenApiAuthInterceptor implements HandlerInterceptor {

    private final JdbcTemplate jdbc;

    public OpenApiAuthInterceptor(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String appId = request.getHeader("X-App-Id");
        String appSecret = request.getHeader("X-App-Secret");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT member_id, member_type, status FROM member WHERE app_id = ? AND app_secret = ?", appId, appSecret);
        if (rows.isEmpty() || !"ACTIVE".equals(String.valueOf(rows.get(0).get("status")))) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"code\":401,\"message\":\"会员身份校验失败\"}");
            return false;
        }
        request.setAttribute("memberId", rows.get(0).get("member_id"));
        request.setAttribute("memberType", rows.get(0).get("member_type"));
        return true;
    }
}
