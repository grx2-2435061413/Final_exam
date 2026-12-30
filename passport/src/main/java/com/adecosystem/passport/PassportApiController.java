package com.adecosystem.passport;

import java.util.LinkedHashMap;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.adecosystem.common.ApiException;

@RestController
@RequestMapping("/api")
public class PassportApiController {

    private final PassportService passportService;

    public PassportApiController(PassportService passportService) {
        this.passportService = passportService;
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        PassportService.Account account = passportService.login(text(body.get("username")), text(body.get("password")));
        return completeLogin(account, text(body.get("client")), text(body.get("state")), request);
    }

    @PostMapping("/register")
    public Map<String, Object> register(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        PassportService.Account account = passportService.register(text(body.get("username")), text(body.get("password")), text(body.get("nickname")));
        return completeLogin(account, text(body.get("client")), text(body.get("state")), request);
    }

    @PostMapping("/ticket/verify")
    public Map<String, Object> verify(@RequestBody Map<String, Object> body) {
        PassportService.Account account = passportService.verifyTicket(text(body.get("code")), text(body.get("client")), text(body.get("secret")));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("uid", account.getUid());
        data.put("nickname", account.getNickname());
        data.put("avatarUrl", account.getAvatarUrl());
        return data;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", "UP");
        data.put("service", "passport");
        return data;
    }

    private Map<String, Object> completeLogin(PassportService.Account account, String client, String state, HttpServletRequest request) {
        HttpSession session = request.getSession(true);
        session.setAttribute("uid", account.getUid());
        session.setAttribute("nickname", account.getNickname());
        session.setMaxInactiveInterval(12 * 60 * 60);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("uid", account.getUid());
        data.put("nickname", account.getNickname());
        if (client == null || client.isBlank()) {
            data.put("redirectUrl", null);
        } else {
            data.put("redirectUrl", passportService.issueTicket(account.getUid(), client, state == null ? "" : state));
        }
        return data;
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
