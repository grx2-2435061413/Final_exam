package com.adecosystem.common;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(prefix = "app.site-auth", name = "enabled", havingValue = "true")
public class LocalAuthService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String PHONE_PATTERN = "^\\d{6}$";

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final int codeExpirySeconds;
    private final int maxPasswordAttempts;
    private final Map<String, CodeEntry> codes = new ConcurrentHashMap<>();

    public LocalAuthService(JdbcTemplate jdbc,
                            PasswordEncoder passwordEncoder,
                            @Value("${app.site-auth.code-expiry-seconds:60}") int codeExpirySeconds,
                            @Value("${app.site-auth.max-password-attempts:3}") int maxPasswordAttempts) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.codeExpirySeconds = codeExpirySeconds;
        this.maxPasswordAttempts = maxPasswordAttempts;
    }

    public Map<String, Object> issueCode(String rawPhone) {
        String phone = phone(rawPhone);
        String code = String.format("%06d", RANDOM.nextInt(1000000));
        codes.put(phone, new CodeEntry(code, System.currentTimeMillis() + codeExpirySeconds * 1000L));
        return Map.of("code", code, "expires_in", codeExpirySeconds);
    }

    public SiteUser register(String rawPhone, String password, String confirm, String rawNickname) {
        String phone = phone(rawPhone);
        String nickname = text(rawNickname, "昵称");
        if (nickname.length() > 30) {
            throw new ApiException("昵称不能超过 30 个字符");
        }
        validatePassword(password, confirm);
        if (findUser(phone) != null) {
            throw new ApiException(409, "该手机号已经注册过，请直接登录", "PHONE_EXISTS");
        }
        String username = nextUsername();
        String userId = Ids.next("u");
        jdbc.update("INSERT INTO site_user(user_id, phone, username, nickname, password_hash, failed_attempts, locked, last_login_at, created_at) VALUES (?, ?, ?, ?, ?, 0, 0, NULL, ?)",
                userId, phone, username, nickname, passwordEncoder.encode(password), TimeUtils.now());
        return new SiteUser(userId, phone, username, nickname);
    }

    public SiteUser login(String rawPhone, String password, String code) {
        String phone = phone(rawPhone);
        if (password == null || password.isBlank()) {
            throw new ApiException("请输入密码");
        }
        if (code == null || code.isBlank()) {
            throw new ApiException(400, "请输入验证码", "INVALID_CODE");
        }
        Map<String, Object> row = userRow(phone);
        if (row == null) {
            throw new ApiException(404, "该手机号还没有注册", "PHONE_NOT_FOUND");
        }
        if (Integer.parseInt(String.valueOf(row.get("locked"))) == 1) {
            throw new ApiException(423, "密码错误次数已达上限，请找回密码", "PASSWORD_LOCKED");
        }
        verifyCode(phone, code);
        if (!passwordEncoder.matches(password, String.valueOf(row.get("password_hash")))) {
            int failed = Integer.parseInt(String.valueOf(row.get("failed_attempts"))) + 1;
            if (failed >= maxPasswordAttempts) {
                jdbc.update("UPDATE site_user SET failed_attempts = ?, locked = 1 WHERE phone = ?", failed, phone);
                throw new ApiException(423, "密码连续错误 " + maxPasswordAttempts + " 次，请找回密码", "PASSWORD_LOCKED");
            }
            jdbc.update("UPDATE site_user SET failed_attempts = ? WHERE phone = ?", failed, phone);
            throw new ApiException(401, "手机号或密码错误，还可尝试 " + (maxPasswordAttempts - failed) + " 次", "PASSWORD_ERROR");
        }
        codes.remove(phone);
        jdbc.update("UPDATE site_user SET failed_attempts = 0, locked = 0, last_login_at = ? WHERE phone = ?", TimeUtils.now(), phone);
        return new SiteUser(String.valueOf(row.get("user_id")), phone,
                String.valueOf(row.get("username")), String.valueOf(row.get("nickname")));
    }

    public SiteUser forgot(String rawPhone, String password, String confirm) {
        String phone = phone(rawPhone);
        validatePassword(password, confirm);
        if (findUser(phone) == null) {
            throw new ApiException(404, "该手机号还没有注册", "PHONE_NOT_FOUND");
        }
        jdbc.update("UPDATE site_user SET password_hash = ?, failed_attempts = 0, locked = 0 WHERE phone = ?",
                passwordEncoder.encode(password), phone);
        return findUser(phone);
    }

    public Map<String, Object> loginAdmin(String rawLoginName, String password) {
        String loginName = text(rawLoginName, "管理员账号");
        if (password == null || password.isBlank()) {
            throw new ApiException("请输入密码");
        }
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT admin_id, login_name, display_name, password_hash, status FROM site_admin WHERE login_name = ?", loginName);
        if (rows.isEmpty()) {
            throw new ApiException(401, "管理员账号或密码错误");
        }
        Map<String, Object> admin = rows.get(0);
        if (!"ACTIVE".equals(String.valueOf(admin.get("status"))) || !passwordEncoder.matches(password, String.valueOf(admin.get("password_hash")))) {
            throw new ApiException(401, "管理员账号或密码错误");
        }
        return Map.of(
                "adminId", admin.get("admin_id"),
                "name", admin.get("display_name"),
                "role", "SITE_ADMIN"
        );
    }

    public SiteUser findByPhone(String phone) {
        Map<String, Object> row = userRow(phone);
        return row == null ? null : new SiteUser(String.valueOf(row.get("user_id")), String.valueOf(row.get("phone")),
                String.valueOf(row.get("username")), String.valueOf(row.get("nickname")));
    }

    public SiteUser findUser(String phone) {
        return findByPhone(phone);
    }

    public Map<String, Object> findAdminById(String adminId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT admin_id, login_name, display_name, status FROM site_admin WHERE admin_id = ?", adminId);
        if (rows.isEmpty() || !"ACTIVE".equals(String.valueOf(rows.get(0).get("status")))) {
            return null;
        }
        return rows.get(0);
    }

    public void changePassword(String sessionPhone, String rawPhone, String password, String confirm) {
        String phone = phone(rawPhone);
        if (sessionPhone == null || !sessionPhone.equals(phone)) {
            throw new ApiException(403, "只能修改当前登录手机号的密码");
        }
        validatePassword(password, confirm);
        if (findUser(phone) == null) {
            throw new ApiException(404, "该手机号还没有注册", "PHONE_NOT_FOUND");
        }
        jdbc.update("UPDATE site_user SET password_hash = ?, failed_attempts = 0, locked = 0 WHERE phone = ?",
                passwordEncoder.encode(password), phone);
    }

    /**
     * 广告点击落地时使用：同一个手机号如果还没有该平台账号，则自动创建本地账号。
     * 随机密码保证用户不能仅凭手机号直接走普通登录，后续可在“修改密码”中设置密码。
     */
    public SiteUser ensureAdUser(String rawPhone) {
        String phone = phone(rawPhone);
        SiteUser existing = findByPhone(phone);
        if (existing != null) {
            return existing;
        }
        String username = nextUsername();
        String userId = Ids.next("u");
        String nickname = phone + "用户";
        jdbc.update("INSERT INTO site_user(user_id, phone, username, nickname, password_hash, failed_attempts, locked, last_login_at, created_at) VALUES (?, ?, ?, ?, ?, 0, 0, NULL, ?)",
                userId, phone, username, nickname, passwordEncoder.encode(Ids.next("adpwd")), TimeUtils.now());
        return new SiteUser(userId, phone, username, nickname);
    }

    private Map<String, Object> userRow(String phone) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT user_id, phone, username, nickname, password_hash, failed_attempts, locked FROM site_user WHERE phone = ?", phone);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private void verifyCode(String phone, String code) {
        CodeEntry entry = codes.get(phone);
        if (entry == null || entry.expiresAt < System.currentTimeMillis()) {
            codes.remove(phone);
            throw new ApiException(400, "验证码已过期，请重新获取", "INVALID_CODE");
        }
        if (!entry.code.equals(code.trim())) {
            throw new ApiException(400, "验证码不正确", "INVALID_CODE");
        }
    }

    private void validatePassword(String password, String confirm) {
        if (password == null || password.length() < 6) {
            throw new ApiException("密码至少 6 位");
        }
        if (!password.equals(confirm)) {
            throw new ApiException("两次输入的密码不一致");
        }
    }

    private String nextUsername() {
        List<String> usernames = jdbc.queryForList("SELECT username FROM site_user", String.class);
        int max = 0;
        for (String value : usernames) {
            if (value != null && value.matches("user\\d+")) {
                try {
                    max = Math.max(max, Integer.parseInt(value.substring(4)));
                } catch (Exception ignored) {
                    // Ignore malformed historical usernames.
                }
            }
        }
        return "user" + (max + 1);
    }

    private static String phone(String value) {
        if (value == null || !value.trim().matches(PHONE_PATTERN)) {
            throw new ApiException("请输入正确的 6 位手机号");
        }
        return value.trim();
    }

    private static String text(Object value, String label) {
        if (value == null || String.valueOf(value).isBlank()) {
            throw new ApiException(label + "不能为空");
        }
        return String.valueOf(value).trim();
    }

    private record CodeEntry(String code, long expiresAt) {
    }
}
