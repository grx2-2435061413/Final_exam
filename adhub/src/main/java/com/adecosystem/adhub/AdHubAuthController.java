package com.adecosystem.adhub;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.adecosystem.common.ApiException;
import com.adecosystem.common.Auth;
import com.adecosystem.common.TimeUtils;

@RestController
@RequestMapping("/api/admin")
public class AdHubAuthController {

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final AdHubAuthService authService;

    public AdHubAuthController(JdbcTemplate jdbc, PasswordEncoder passwordEncoder, AdHubAuthService authService) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.authService = authService;
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, Object> body, HttpSession session,
                                     HttpServletRequest request, HttpServletResponse response) {
        String username = text(body.get("username"), "账号");
        String password = text(body.get("password"), "密码");
        String requestedRole = optional(body.get("role"));
        if (requestedRole != null) {
            requestedRole = requestedRole.toUpperCase();
            if (!AdHubAuthService.ROLE_ADMIN.equals(requestedRole)
                    && !AdHubAuthService.ROLE_ADVERTISER.equals(requestedRole)
                    && !AdHubAuthService.ROLE_PUBLISHER.equals(requestedRole)) {
                throw new ApiException("登录身份不正确");
            }
        }
        boolean remember = Boolean.parseBoolean(String.valueOf(body.get("remember")));

        String role;
        String subject;
        if (AdHubAuthService.ROLE_ADMIN.equals(requestedRole) || requestedRole == null) {
            List<Map<String, Object>> admins = jdbc.queryForList(
                    "SELECT admin_id, password_hash, display_name, status FROM platform_admin WHERE login_name = ?", username);
            if (!admins.isEmpty()) {
                Map<String, Object> admin = admins.get(0);
                if ("ACTIVE".equals(String.valueOf(admin.get("status")))
                        && passwordEncoder.matches(password, String.valueOf(admin.get("password_hash")))) {
                    Auth.bindAdmin(session, String.valueOf(admin.get("admin_id")), AdHubAuthService.ROLE_ADMIN,
                            String.valueOf(admin.get("display_name")));
                    session.removeAttribute("memberId");
                    role = AdHubAuthService.ROLE_ADMIN;
                    subject = "P:" + admin.get("admin_id");
                } else {
                    throw new ApiException(401, "账号或密码错误");
                }
            } else if (AdHubAuthService.ROLE_ADMIN.equals(requestedRole)) {
                throw new ApiException(401, "账号或密码错误");
            } else {
                Map<String, Object> account = findAccount(username);
                role = bindAccount(session, account, password, null);
                subject = "B:" + account.get("account_id");
            }
        } else {
            Map<String, Object> account = findAccount(username);
            role = bindAccount(session, account, password, requestedRole);
            subject = "B:" + account.get("account_id");
        }

        if (remember) {
            authService.issueRemember(response, subject);
        } else {
            authService.clearRemember(response);
        }
        Map<String, Object> data = me(session);
        data.put("home", authService.homeForRole(role));
        return data;
    }

    @GetMapping("/me")
    public Map<String, Object> me(HttpSession session) {
        if (Auth.adminId(session) == null) {
            throw new ApiException(401, "请先登录择点广告");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("adminId", Auth.adminId(session));
        data.put("role", Auth.adminRole(session));
        data.put("name", session.getAttribute("adminName"));
        data.put("memberId", Auth.memberId(session));
        return data;
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(HttpServletRequest request, HttpServletResponse response) {
        authService.clearRemember(response);
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return Map.of("ok", true);
    }

    private Map<String, Object> findAccount(String username) {
        List<Map<String, Object>> accounts = jdbc.queryForList(
                "SELECT a.account_id, a.member_id, a.password_hash, a.role, a.status AS account_status, m.status AS member_status, m.member_name FROM b_end_account a LEFT JOIN member m ON a.member_id = m.member_id WHERE a.login_name = ?",
                username);
        if (accounts.isEmpty()) {
            throw new ApiException(401, "账号或密码错误");
        }
        return accounts.get(0);
    }

    /**
     * 校验 B 端账号状态、密码以及所选登录身份；成功后写入会话。
     */
    private String bindAccount(HttpSession session, Map<String, Object> account, String password, String requestedRole) {
        if (!"ACTIVE".equals(String.valueOf(account.get("account_status")))
                || !"ACTIVE".equals(String.valueOf(account.get("member_status")))
                || !passwordEncoder.matches(password, String.valueOf(account.get("password_hash")))) {
            throw new ApiException(401, "账号或密码错误");
        }
        String accountRole = String.valueOf(account.get("role"));
        if (requestedRole != null && !requestedRole.equals(accountRole)) {
            throw new ApiException(401, "账号或密码错误");
        }
        Auth.bindAdmin(session, String.valueOf(account.get("account_id")), accountRole,
                String.valueOf(account.get("member_name")));
        session.setAttribute("memberId", account.get("member_id"));
        jdbc.update("UPDATE b_end_account SET last_login_at = ? WHERE account_id = ?", TimeUtils.now(), account.get("account_id"));
        return accountRole;
    }

    private static String text(Object value, String label) {
        if (value == null || String.valueOf(value).isBlank()) {
            throw new ApiException(label + "不能为空");
        }
        return String.valueOf(value).trim();
    }

    private static String optional(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value).trim();
    }
}
