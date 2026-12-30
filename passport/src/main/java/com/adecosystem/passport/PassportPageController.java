package com.adecosystem.passport;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.adecosystem.common.ApiException;

@Controller
public class PassportPageController {

    private final PassportSettings settings;
    private final PassportService passportService;

    public PassportPageController(PassportSettings settings, PassportService passportService) {
        this.settings = settings;
        this.passportService = passportService;
    }

    @GetMapping("/")
    public String root() {
        return "redirect:/login";
    }

    @GetMapping("/login")
    public String loginPage() {
        return "forward:/login.html";
    }

    @GetMapping("/authorize")
    public String authorize(@RequestParam("client") String client,
                            @RequestParam(value = "state", required = false) String state,
                            HttpServletRequest request) {
        settings.requireClient(client);
        HttpSession session = request.getSession(false);
        Object uid = session == null ? null : session.getAttribute("uid");
        if (uid == null) {
            return "redirect:/login?client=" + encode(client) + "&state=" + encode(state == null ? "" : state);
        }
        return "redirect:" + passportService.issueTicket(String.valueOf(uid), client, state == null ? "" : state);
    }

    @GetMapping("/logout")
    public String logout(@RequestParam(value = "returnUrl", required = false) String returnUrl,
                         HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        if (settings.isAllowedReturnUrl(returnUrl)) {
            return "redirect:" + returnUrl;
        }
        return "redirect:/login";
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
