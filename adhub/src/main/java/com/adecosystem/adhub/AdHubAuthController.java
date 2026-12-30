package com.adecosystem.adhub;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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

    public AdHubAuthController(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, Object> body, HttpSession session) {
        String username = text(body.get("username"), "用户名");
        String password = text(body.get("password"), "密码");
        List<Map<String, Object>> admins = jdbc.queryForList("SELECT admin_id, password_hash, display_name, status FROM platform_admin WHERE login_name = ?", username);
        if (!admins.isEmpty()) {
            Map<String, Object> admin = admins.get(0);
            if (!"ACTIVE".equals(String.valueOf(admin.get("status"))) || !passwordEncoder.matches(password, String.valueOf(admin.get("password_hash")))) {
                throw new ApiException(401, "用户名或密码错误");
            }
            session.setAttribute("adminId", admin.get("admin_id"));
            session.setAttribute("adminRole", "PLATFORM_ADMIN");
            session.setAttribute("adminName", admin.get("display_name"));
            session.removeAttribute("memberId");
            return me(session);
        }
        List<Map<String, Object>> accounts = jdbc.queryForList("SELECT a.account_id, a.member_id, a.password_hash, a.role, a.status AS account_status, m.status AS member_status, m.member_name FROM b_end_account a LEFT JOIN member m ON a.member_id = m.member_id WHERE a.login_name = ?", username);
        if (accounts.isEmpty()) {
            throw new ApiException(401, "用户名或密码错误");
        }
        Map<String, Object> account = accounts.get(0);
        if (!"ACTIVE".equals(String.valueOf(account.get("account_status"))) || !"ACTIVE".equals(String.valueOf(account.get("member_status")))
                || !passwordEncoder.matches(password, String.valueOf(account.get("password_hash")))) {
            throw new ApiException(401, "用户名或密码错误");
        }
        session.setAttribute("adminId", account.get("account_id"));
        session.setAttribute("adminRole", account.get("role"));
        session.setAttribute("adminName", account.get("member_name"));
        session.setAttribute("memberId", account.get("member_id"));
        jdbc.update("UPDATE b_end_account SET last_login_at = ? WHERE account_id = ?", TimeUtils.now(), account.get("account_id"));
        return me(session);
    }

    @GetMapping("/me")
    public Map<String, Object> me(HttpSession session) {
        if (Auth.adminId(session) == null) {
            throw new ApiException(401, "请先登录广告平台");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("adminId", Auth.adminId(session));
        data.put("role", Auth.adminRole(session));
        data.put("name", session.getAttribute("adminName"));
        data.put("memberId", Auth.memberId(session));
        return data;
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(HttpSession session) {
        session.invalidate();
        return Map.of("ok", true);
    }

    private static String text(Object value, String label) {
        if (value == null || String.valueOf(value).isBlank()) {
            throw new ApiException(label + "不能为空");
        }
        return String.valueOf(value).trim();
    }
}
