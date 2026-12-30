package com.adecosystem.video;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.adecosystem.common.ApiException;
import com.adecosystem.common.PassportClient;
import com.adecosystem.common.SsoUser;
import com.adecosystem.common.TimeUtils;

@Controller
public class VideoSsoController {

    private final PassportClient passportClient;
    private final JdbcTemplate jdbc;
    private final String siteBaseUrl;
    private final String passportBaseUrl;

    public VideoSsoController(PassportClient passportClient, JdbcTemplate jdbc,
                             @Value("${app.passport.site-base-url}") String siteBaseUrl,
                             @Value("${app.passport.base-url}") String passportBaseUrl) {
        this.passportClient = passportClient;
        this.jdbc = jdbc;
        this.siteBaseUrl = siteBaseUrl;
        this.passportBaseUrl = passportBaseUrl;
    }

    @GetMapping("/login")
    public String login(@RequestParam(value = "returnUrl", required = false) String returnUrl, HttpServletRequest request) {
        String target = safeLocalPath(returnUrl);
        HttpSession session = request.getSession(true);
        if (session.getAttribute("uid") != null) {
            return "redirect:" + target;
        }
        session.setAttribute("returnUrl", target);
        session.setAttribute("ssoState", UUID.randomUUID().toString().replace("-", ""));
        return "redirect:" + passportClient.authorizeUrl(String.valueOf(session.getAttribute("ssoState")));
    }

    @GetMapping("/sso/callback")
    public String callback(@RequestParam("code") String code,
                           @RequestParam(value = "state", required = false) String state,
                           HttpServletRequest request) {
        HttpSession session = request.getSession(true);
        Object expected = session.getAttribute("ssoState");
        if (expected == null || state == null || !expected.equals(state)) {
            throw new ApiException("登录状态校验失败，请重新登录");
        }
        SsoUser user = passportClient.verify(code);
        jdbc.update("INSERT INTO site_user(uid, nickname, avatar_url, last_login_at) VALUES (?, ?, ?, ?) ON DUPLICATE KEY UPDATE nickname=VALUES(nickname), avatar_url=VALUES(avatar_url), last_login_at=VALUES(last_login_at)",
                user.getUid(), user.getNickname(), user.getAvatarUrl(), TimeUtils.now());
        session.setAttribute("uid", user.getUid());
        session.setAttribute("nickname", user.getNickname());
        Object target = session.getAttribute("returnUrl");
        session.removeAttribute("ssoState");
        session.removeAttribute("returnUrl");
        return "redirect:" + safeLocalPath(target == null ? null : String.valueOf(target));
    }

    @GetMapping("/logout")
    public String logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return "redirect:" + passportBaseUrl + "/logout?returnUrl=" + encode(siteBaseUrl);
    }

    private static String safeLocalPath(String value) {
        if (value == null || value.isBlank()) {
            return "/";
        }
        if (!value.startsWith("/") || value.startsWith("//") || value.contains("\r") || value.contains("\n")) {
            return "/";
        }
        return value;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}

