package com.adecosystem.shop;

import java.io.IOException;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.adecosystem.common.AdLandingToken;
import com.adecosystem.common.AdminRememberMeService;
import com.adecosystem.common.ApiException;
import com.adecosystem.common.Auth;
import com.adecosystem.common.LocalAuthService;
import com.adecosystem.common.RememberMeService;
import com.adecosystem.common.SiteUser;

/**
 * 广告落地跳转：媒体/广告端带上签名令牌，电商端校验后自动登录对应手机号用户并打开商品详情。
 * 该路径位于 /api/auth/** 下，不经过普通用户拦截器，令牌本身就是凭据。
 */
@RestController
@RequestMapping("/api/auth")
public class ShopAuthController {

    private final LocalAuthService authService;
    private final AdminRememberMeService adminRememberMeService;
    private final RememberMeService rememberMeService;
    private final String adLandingSecret;

    public ShopAuthController(LocalAuthService authService,
                              AdminRememberMeService adminRememberMeService,
                              RememberMeService rememberMeService,
                              @Value("${app.ad-landing.secret}") String adLandingSecret) {
        this.authService = authService;
        this.adminRememberMeService = adminRememberMeService;
        this.rememberMeService = rememberMeService;
        this.adLandingSecret = adLandingSecret;
    }

    @GetMapping("/ad-landing")
    public void adLanding(@RequestParam(value = "token", required = false) String token,
                          HttpServletRequest request, HttpServletResponse response) throws IOException {
        AdLandingToken.Landing landing = AdLandingToken.verify(token, adLandingSecret);
        String path = landing.path();
        if (path == null || !path.startsWith("/product.html") || path.contains("\r") || path.contains("\n")) {
            throw new ApiException(400, "广告跳转地址无效");
        }
        SiteUser user = authService.ensureAdUser(landing.phone());
        HttpSession session = request.getSession(true);
        Auth.bindUser(session, user.phone(), user.username(), user.nickname(), user.userId());
        // 落地后当前身份必须是用户，同时刷新用户的保持登录，避免旧手机号的 Cookie 覆盖身份。
        adminRememberMeService.clear(response);
        rememberMeService.issue(response, user.phone());
        response.sendRedirect(request.getContextPath() + path);
    }
}
