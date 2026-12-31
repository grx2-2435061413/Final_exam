package com.adecosystem.adhub;

import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.adecosystem.common.Auth;
import com.adecosystem.common.RememberMeService;

/**
 * 择点广告的登录态恢复：会话优先，没有会话时从 ADHUB_REMEMBER 签名 Cookie 恢复。
 * 令牌 subject 为 P:adminId（平台管理员）或 B:accountId（投放商 / 广告位提供者）。
 */
@Service
public class AdHubAuthService {

    public static final String ROLE_ADMIN = "PLATFORM_ADMIN";
    public static final String ROLE_ADVERTISER = "ADVERTISER";
    public static final String ROLE_PUBLISHER = "PUBLISHER";

    private final JdbcTemplate jdbc;
    private final RememberMeService rememberMeService;

    public AdHubAuthService(JdbcTemplate jdbc, RememberMeService adHubRememberMeService) {
        this.jdbc = jdbc;
        this.rememberMeService = adHubRememberMeService;
    }

    public void issueRemember(HttpServletResponse response, String subject) {
        rememberMeService.issue(response, subject);
    }

    public void clearRemember(HttpServletResponse response) {
        rememberMeService.clear(response);
    }

    /**
     * 返回当前登录角色；没有登录态时返回 null。如果通过 Cookie 恢复，会同时写回会话。
     */
    public String restore(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        String existingRole = Auth.adminRole(session);
        if (Auth.adminId(session) != null && existingRole != null) {
            return existingRole;
        }
        String subject = rememberMeService.resolve(request);
        if (subject == null) {
            return null;
        }
        String role = bindFromSubject(request.getSession(true), subject);
        return role;
    }

    /**
     * 根据令牌 subject 查找账号并绑定到会话，账号不存在或已停用时返回 null。
     */
    public String bindFromSubject(HttpSession session, String subject) {
        if (subject == null || subject.length() < 3) {
            return null;
        }
        if (subject.startsWith("P:")) {
            String adminId = subject.substring(2);
            List<Map<String, Object>> admins = jdbc.queryForList(
                    "SELECT admin_id, display_name FROM platform_admin WHERE admin_id = ? AND status = 'ACTIVE'", adminId);
            if (admins.isEmpty()) {
                return null;
            }
            Map<String, Object> admin = admins.get(0);
            Auth.bindAdmin(session, String.valueOf(admin.get("admin_id")), ROLE_ADMIN, String.valueOf(admin.get("display_name")));
            session.removeAttribute("memberId");
            return ROLE_ADMIN;
        }
        if (subject.startsWith("B:")) {
            String accountId = subject.substring(2);
            List<Map<String, Object>> accounts = jdbc.queryForList(
                    "SELECT a.account_id, a.member_id, a.role, a.status AS account_status, m.status AS member_status, m.member_name FROM b_end_account a LEFT JOIN member m ON a.member_id = m.member_id WHERE a.account_id = ?",
                    accountId);
            if (accounts.isEmpty()) {
                return null;
            }
            Map<String, Object> account = accounts.get(0);
            if (!"ACTIVE".equals(String.valueOf(account.get("account_status")))
                    || !"ACTIVE".equals(String.valueOf(account.get("member_status")))) {
                return null;
            }
            Auth.bindAdmin(session, String.valueOf(account.get("account_id")), String.valueOf(account.get("role")),
                    String.valueOf(account.get("member_name")));
            session.setAttribute("memberId", account.get("member_id"));
            return String.valueOf(account.get("role"));
        }
        return null;
    }

    public String homeForRole(String role) {
        if (ROLE_ADMIN.equals(role)) {
            return "system.html";
        }
        if (ROLE_ADVERTISER.equals(role)) {
            return "advertiser.html";
        }
        if (ROLE_PUBLISHER.equals(role)) {
            return "publisher.html";
        }
        return "index.html";
    }

    /**
     * 未登录时跳转登录页，并带上角色页签，方便直接落到对应身份。
     */
    public String roleQuery(String pageRole) {
        if (ROLE_ADMIN.equals(pageRole)) {
            return "admin";
        }
        if (ROLE_ADVERTISER.equals(pageRole)) {
            return "advertiser";
        }
        if (ROLE_PUBLISHER.equals(pageRole)) {
            return "publisher";
        }
        return "";
    }
}
