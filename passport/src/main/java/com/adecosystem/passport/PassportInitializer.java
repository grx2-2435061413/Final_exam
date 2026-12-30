package com.adecosystem.passport;

import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.adecosystem.common.Ids;
import com.adecosystem.common.TimeUtils;

@Component
public class PassportInitializer implements CommandLineRunner {

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;

    public PassportInitializer(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM user_account WHERE username = 'demo'", Integer.class);
        if (count != null && count == 0) {
            jdbc.update("INSERT INTO user_account(uid, username, password_hash, nickname, avatar_url, status, created_at, updated_at) VALUES (?, ?, ?, ?, ?, 'ACTIVE', ?, ?)",
                    Ids.next("u"), "demo", passwordEncoder.encode("123456"), "演示用户", null, TimeUtils.now(), TimeUtils.now());
        }
    }
}
