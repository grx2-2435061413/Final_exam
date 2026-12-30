package com.adecosystem.passport;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.adecosystem.common.ApiException;
import com.adecosystem.common.Ids;
import com.adecosystem.common.TimeUtils;

@Service
public class PassportService {

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final PassportSettings settings;

    public PassportService(JdbcTemplate jdbc, PasswordEncoder passwordEncoder, PassportSettings settings) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.settings = settings;
    }

    public Account login(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            throw new ApiException("请输入用户名和密码");
        }
        Account account = findByUsername(username.trim());
        if (account == null || !passwordEncoder.matches(password, account.getPasswordHash())) {
            throw new ApiException(401, "用户名或密码错误");
        }
        if (!"ACTIVE".equals(account.getStatus())) {
            throw new ApiException(403, "该账号已被禁用");
        }
        return account;
    }

    public Account register(String username, String password, String nickname) {
        String name = username == null ? "" : username.trim();
        if (name.length() < 3 || name.length() > 30) {
            throw new ApiException("用户名长度应为 3-30 个字符");
        }
        if (password == null || password.length() < 6) {
            throw new ApiException("密码长度至少为 6 位");
        }
        if (findByUsername(name) != null) {
            throw new ApiException("用户名已存在");
        }
        Account account = new Account();
        account.setUid(Ids.next("u"));
        account.setUsername(name);
        account.setPasswordHash(passwordEncoder.encode(password));
        account.setNickname(nickname == null || nickname.isBlank() ? name : nickname.trim());
        account.setStatus("ACTIVE");
        LocalDateTime now = TimeUtils.now();
        account.setCreatedAt(now);
        account.setUpdatedAt(now);
        try {
            jdbc.update("INSERT INTO user_account(uid, username, password_hash, nickname, avatar_url, status, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    account.getUid(), account.getUsername(), account.getPasswordHash(), account.getNickname(),
                    account.getAvatarUrl(), account.getStatus(), now, now);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException("用户名已存在");
        }
        return account;
    }

    public Account findByUid(String uid) {
        try {
            return jdbc.queryForObject("SELECT uid, username, password_hash, nickname, avatar_url, status, created_at, updated_at FROM user_account WHERE uid = ?",
                    (rs, rowNum) -> {
                        Account a = new Account();
                        a.setUid(rs.getString("uid"));
                        a.setUsername(rs.getString("username"));
                        a.setPasswordHash(rs.getString("password_hash"));
                        a.setNickname(rs.getString("nickname"));
                        a.setAvatarUrl(rs.getString("avatar_url"));
                        a.setStatus(rs.getString("status"));
                        a.setCreatedAt(rs.getObject("created_at", LocalDateTime.class));
                        a.setUpdatedAt(rs.getObject("updated_at", LocalDateTime.class));
                        return a;
                    }, uid);
        } catch (EmptyResultDataAccessException ex) {
            return null;
        }
    }

    public String issueTicket(String uid, String client, String state) {
        PassportSettings.ClientInfo info = settings.requireClient(client);
        String code = UUID.randomUUID().toString().replace("-", "");
        LocalDateTime now = TimeUtils.now();
        jdbc.update("INSERT INTO login_ticket(code, uid, client, state, expires_at, used, created_at) VALUES (?, ?, ?, ?, ?, 0, ?)",
                code, uid, client, state, now.plusMinutes(2), now);
        String callback = info.getCallbackUrl();
        return callback + (callback.contains("?") ? "&" : "?") + "code=" + encode(code) + "&state=" + encode(state == null ? "" : state);
    }

    @Transactional
    public Account verifyTicket(String code, String client, String secret) {
        if (code == null || code.isBlank() || client == null || client.isBlank()) {
            throw new ApiException("登录票据不完整");
        }
        PassportSettings.ClientInfo info = settings.requireClient(client);
        if (!info.getSecret().equals(secret)) {
            throw new ApiException(403, "接入站点校验失败");
        }
        Ticket ticket;
        try {
            ticket = jdbc.queryForObject("SELECT code, uid, client, state, expires_at, used FROM login_ticket WHERE code = ?",
                    (rs, rowNum) -> new Ticket(rs.getString("code"), rs.getString("uid"), rs.getString("client"),
                            rs.getString("state"), rs.getObject("expires_at", LocalDateTime.class), rs.getInt("used")), code);
        } catch (EmptyResultDataAccessException ex) {
            throw new ApiException("登录票据不存在或已失效");
        }
        if (!client.equals(ticket.getClient()) || ticket.getUsed() == 1 || ticket.getExpiresAt().isBefore(TimeUtils.now())) {
            throw new ApiException("登录票据不存在或已失效");
        }
        int changed = jdbc.update("UPDATE login_ticket SET used = 1 WHERE code = ? AND used = 0", code);
        if (changed == 0) {
            throw new ApiException("登录票据已使用");
        }
        Account account = findByUid(ticket.getUid());
        if (account == null || !"ACTIVE".equals(account.getStatus())) {
            throw new ApiException("账号不存在或已被禁用");
        }
        return account;
    }

    private Account findByUsername(String username) {
        try {
            return jdbc.queryForObject("SELECT uid, username, password_hash, nickname, avatar_url, status, created_at, updated_at FROM user_account WHERE username = ?",
                    (rs, rowNum) -> {
                        Account a = new Account();
                        a.setUid(rs.getString("uid"));
                        a.setUsername(rs.getString("username"));
                        a.setPasswordHash(rs.getString("password_hash"));
                        a.setNickname(rs.getString("nickname"));
                        a.setAvatarUrl(rs.getString("avatar_url"));
                        a.setStatus(rs.getString("status"));
                        a.setCreatedAt(rs.getObject("created_at", LocalDateTime.class));
                        a.setUpdatedAt(rs.getObject("updated_at", LocalDateTime.class));
                        return a;
                    }, username);
        } catch (EmptyResultDataAccessException ex) {
            return null;
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    public static class Account {
        private String uid;
        private String username;
        private String passwordHash;
        private String nickname;
        private String avatarUrl;
        private String status;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;

        public String getUid() {
            return uid;
        }

        public void setUid(String uid) {
            this.uid = uid;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPasswordHash() {
            return passwordHash;
        }

        public void setPasswordHash(String passwordHash) {
            this.passwordHash = passwordHash;
        }

        public String getNickname() {
            return nickname;
        }

        public void setNickname(String nickname) {
            this.nickname = nickname;
        }

        public String getAvatarUrl() {
            return avatarUrl;
        }

        public void setAvatarUrl(String avatarUrl) {
            this.avatarUrl = avatarUrl;
        }

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public LocalDateTime getCreatedAt() {
            return createdAt;
        }

        public void setCreatedAt(LocalDateTime createdAt) {
            this.createdAt = createdAt;
        }

        public LocalDateTime getUpdatedAt() {
            return updatedAt;
        }

        public void setUpdatedAt(LocalDateTime updatedAt) {
            this.updatedAt = updatedAt;
        }
    }

    public static class Ticket {
        private final String code;
        private final String uid;
        private final String client;
        private final String state;
        private final LocalDateTime expiresAt;
        private final int used;

        public Ticket(String code, String uid, String client, String state, LocalDateTime expiresAt, int used) {
            this.code = code;
            this.uid = uid;
            this.client = client;
            this.state = state;
            this.expiresAt = expiresAt;
            this.used = used;
        }

        public String getCode() {
            return code;
        }

        public String getUid() {
            return uid;
        }

        public String getClient() {
            return client;
        }

        public String getState() {
            return state;
        }

        public LocalDateTime getExpiresAt() {
            return expiresAt;
        }

        public int getUsed() {
            return used;
        }
    }
}
