package com.adecosystem.common;

import java.util.LinkedHashMap;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@ConditionalOnProperty(prefix = "app.site-auth", name = "enabled", havingValue = "true")
public class LocalAuthController {

    private final LocalAuthService authService;
    private final RememberMeService rememberMeService;
    private final AdminRememberMeService adminRememberMeService;

    public LocalAuthController(LocalAuthService authService, RememberMeService rememberMeService,
                               AdminRememberMeService adminRememberMeService) {
        this.authService = authService;
        this.rememberMeService = rememberMeService;
        this.adminRememberMeService = adminRememberMeService;
    }

    @PostMapping("/code")
    public Map<String, Object> code(@RequestBody Map<String, Object> body) {
        return authService.issueCode(text(body.get("phone"), "手机号"));
    }

    @PostMapping("/register")
    public Map<String, Object> register(@RequestBody Map<String, Object> body) {
        SiteUser user = authService.register(text(body.get("phone"), "手机号"), text(body.get("password"), "密码"),
                text(body.get("confirm_password"), "确认密码"), text(body.get("nickname"), "昵称"));
        return userPayload(user);
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, Object> body, HttpServletRequest request,
                                    HttpServletResponse response) {
        SiteUser user = authService.login(text(body.get("phone"), "手机号"), text(body.get("password"), "密码"),
                text(body.get("code"), "验证码"));
        HttpSession session = request.getSession(true);
        Auth.bindUser(session, user.phone(), user.username(), user.nickname(), user.userId());
        if (Boolean.parseBoolean(String.valueOf(body.get("remember")))) {
            rememberMeService.issue(response, user.phone());
        } else {
            rememberMeService.clear(response);
        }
        adminRememberMeService.clear(response);
        Map<String, Object> data = userPayload(user);
        data.put("type", "user");
        return data;
    }

    @PostMapping("/admin-login")
    public Map<String, Object> adminLogin(@RequestBody Map<String, Object> body, HttpServletRequest request,
                                         HttpServletResponse response) {
        Map<String, Object> admin = authService.loginAdmin(text(body.get("username"), "管理员账号"), text(body.get("password"), "密码"));
        HttpSession session = request.getSession(true);
        Auth.bindAdmin(session, String.valueOf(admin.get("adminId")), "SITE_ADMIN", String.valueOf(admin.get("name")));
        rememberMeService.clear(response);
        if (Boolean.parseBoolean(String.valueOf(body.get("remember")))) {
            adminRememberMeService.issue(response, String.valueOf(admin.get("adminId")));
        } else {
            adminRememberMeService.clear(response);
        }
        Map<String, Object> data = new LinkedHashMap<>(admin);
        data.put("type", "admin");
        return data;
    }

    @PostMapping("/forgot")
    public Map<String, Object> forgot(@RequestBody Map<String, Object> body) {
        authService.forgot(text(body.get("phone"), "手机号"), text(body.get("password"), "新密码"),
                text(body.get("confirm_password"), "确认密码"));
        return Map.of("ok", true);
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(HttpServletRequest request, HttpServletResponse response) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        rememberMeService.clear(response);
        adminRememberMeService.clear(response);
        return Map.of("ok", true);
    }

    @PostMapping("/change-password")
    public Map<String, Object> changePassword(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        String sessionPhone = Auth.uid(session);
        if (sessionPhone == null) {
            throw new ApiException(401, "请先登录");
        }
        authService.changePassword(sessionPhone, text(body.get("phone"), "手机号"),
                text(body.get("password"), "新密码"), text(body.get("confirm_password"), "确认密码"));
        return Map.of("ok", true);
    }

    @GetMapping("/me")
    public Map<String, Object> me(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (Auth.adminId(session) != null) {
            return adminPayload(session);
        }
        if (Auth.uid(session) == null) {
            String adminId = adminRememberMeService.resolve(request);
            if (adminId != null) {
                Map<String, Object> admin = authService.findAdminById(adminId);
                if (admin != null) {
                    session = request.getSession(true);
                    Auth.bindAdmin(session, String.valueOf(admin.get("admin_id")), "SITE_ADMIN", String.valueOf(admin.get("display_name")));
                    return adminPayload(session);
                }
            }
        }
        if (Auth.uid(session) == null) {
            String phone = rememberMeService.resolve(request);
            if (phone != null) {
                SiteUser user = authService.findByPhone(phone);
                if (user != null) {
                    session = request.getSession(true);
                    Auth.bindUser(session, user.phone(), user.username(), user.nickname(), user.userId());
                }
            }
        }
        String phone = Auth.uid(session);
        if (phone == null) {
            throw new ApiException(401, "请先登录");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("type", "user");
        data.put("uid", phone);
        data.put("phone", phone);
        data.put("username", Auth.username(session));
        data.put("nickname", Auth.nickname(session));
        return data;
    }

    private static Map<String, Object> adminPayload(HttpSession session) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("type", "admin");
        data.put("adminId", Auth.adminId(session));
        data.put("name", Auth.adminName(session));
        data.put("role", Auth.adminRole(session));
        return data;
    }

    private static Map<String, Object> userPayload(SiteUser user) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("uid", user.phone());
        data.put("phone", user.phone());
        data.put("username", user.username());
        data.put("nickname", user.nickname());
        data.put("siteUserId", user.userId());
        return data;
    }

    private static String text(Object value, String label) {
        if (value == null || String.valueOf(value).isBlank()) {
            throw new ApiException(label + "不能为空");
        }
        return String.valueOf(value).trim();
    }
}
