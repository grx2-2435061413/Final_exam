package com.adecosystem.common;

import javax.servlet.http.HttpSession;

public final class Auth {

    private Auth() {
    }

    public static String uid(HttpSession session) {
        Object value = session == null ? null : session.getAttribute("uid");
        return value == null ? null : String.valueOf(value);
    }

    public static String nickname(HttpSession session) {
        Object value = session == null ? null : session.getAttribute("nickname");
        return value == null ? "用户" : String.valueOf(value);
    }

    public static String adminId(HttpSession session) {
        Object value = session == null ? null : session.getAttribute("adminId");
        return value == null ? null : String.valueOf(value);
    }

    public static String adminRole(HttpSession session) {
        Object value = session == null ? null : session.getAttribute("adminRole");
        return value == null ? null : String.valueOf(value);
    }

    public static String memberId(HttpSession session) {
        Object value = session == null ? null : session.getAttribute("memberId");
        return value == null ? null : String.valueOf(value);
    }

    public static void requireRole(HttpSession session, String... roles) {
        String current = adminRole(session);
        if (current == null) {
            throw new ApiException(401, "请先登录");
        }
        for (String role : roles) {
            if (role.equals(current)) {
                return;
            }
        }
        throw new ApiException(403, "无权执行该操作");
    }
}
