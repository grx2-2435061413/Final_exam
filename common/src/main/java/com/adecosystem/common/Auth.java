package com.adecosystem.common;

import javax.servlet.http.HttpSession;

public final class Auth {

    private Auth() {
    }

    public static String uid(HttpSession session) {
        Object value = session == null ? null : session.getAttribute("uid");
        return value == null ? null : String.valueOf(value);
    }

    public static String username(HttpSession session) {
        Object value = session == null ? null : session.getAttribute("username");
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

    public static String adminName(HttpSession session) {
        Object value = session == null ? null : session.getAttribute("adminName");
        return value == null ? "管理员" : String.valueOf(value);
    }

    public static String memberId(HttpSession session) {
        Object value = session == null ? null : session.getAttribute("memberId");
        return value == null ? null : String.valueOf(value);
    }

    public static void bindUser(HttpSession session, String phone, String username, String nickname, String siteUserId) {
        clearAdmin(session);
        session.setAttribute("uid", phone);
        session.setAttribute("username", username);
        session.setAttribute("nickname", nickname);
        session.setAttribute("siteUserId", siteUserId);
    }

    public static void bindAdmin(HttpSession session, String adminId, String role, String adminName) {
        clearUser(session);
        session.setAttribute("adminId", adminId);
        session.setAttribute("adminRole", role);
        session.setAttribute("adminName", adminName);
    }

    public static void clearUser(HttpSession session) {
        if (session == null) {
            return;
        }
        session.removeAttribute("uid");
        session.removeAttribute("username");
        session.removeAttribute("nickname");
        session.removeAttribute("siteUserId");
    }

    public static void clearAdmin(HttpSession session) {
        if (session == null) {
            return;
        }
        session.removeAttribute("adminId");
        session.removeAttribute("adminRole");
        session.removeAttribute("adminName");
        session.removeAttribute("memberId");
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
