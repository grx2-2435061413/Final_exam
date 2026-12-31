package com.adecosystem.adhub;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.adecosystem.common.ApiException;

@RestController
@RequestMapping("/openapi/member")
public class MemberApiController {

    private final AdHubManagementService service;

    public MemberApiController(AdHubManagementService service) {
        this.service = service;
    }

    @GetMapping("/ads")
    public Map<String, Object> ads(@RequestAttribute("memberId") String memberId,
                                   @RequestAttribute("memberType") String memberType) {
        requireType(memberType, "ECOMMERCE", "只有电商会员可以管理广告");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("ads", service.advertiserAds(memberId));
        return ok(data);
    }

    @PostMapping("/ads")
    public Map<String, Object> create(@RequestAttribute("memberId") String memberId,
                                      @RequestAttribute("memberType") String memberType,
                                      @RequestBody Map<String, Object> body) {
        requireType(memberType, "ECOMMERCE", "只有电商会员可以创建广告");
        boolean submit = Boolean.parseBoolean(String.valueOf(body.getOrDefault("submit", "false")));
        return ok(service.createAd(memberId, service.advertiserAccountId(memberId), body, submit));
    }

    @PutMapping("/ads/{adId}")
    public Map<String, Object> update(@RequestAttribute("memberId") String memberId,
                                      @RequestAttribute("memberType") String memberType,
                                      @PathVariable("adId") String adId,
                                      @RequestBody Map<String, Object> body) {
        requireType(memberType, "ECOMMERCE", "只有电商会员可以修改广告");
        return ok(service.updateAd(adId, memberId, body));
    }

    @PostMapping("/ads/{adId}/submit")
    public Map<String, Object> submit(@RequestAttribute("memberId") String memberId,
                                      @RequestAttribute("memberType") String memberType,
                                      @PathVariable("adId") String adId) {
        requireType(memberType, "ECOMMERCE", "只有电商会员可以提交广告");
        service.submitAd(adId, memberId);
        return ok(Map.of("ok", true));
    }

    @PostMapping("/ads/{adId}/pause")
    public Map<String, Object> pause(@RequestAttribute("memberId") String memberId,
                                     @RequestAttribute("memberType") String memberType,
                                     @PathVariable("adId") String adId,
                                     @RequestBody(required = false) Map<String, Object> body) {
        requireType(memberType, "ECOMMERCE", "只有电商会员可以暂停广告");
        boolean paused = body != null && Boolean.parseBoolean(String.valueOf(body.getOrDefault("paused", "false")));
        service.pauseAd(adId, memberId, paused);
        return ok(Map.of("ok", true));
    }

    @GetMapping("/stats")
    public Map<String, Object> stats(@RequestAttribute("memberId") String memberId,
                                     @RequestAttribute("memberType") String memberType) {
        requireType(memberType, "ECOMMERCE", "只有电商会员可以查看广告统计");
        Map<String, Object> data = service.advertiserStats(memberId);
        data.put("trend", service.advertiserTrend(memberId));
        return ok(data);
    }

    private void requireType(String actual, String expected, String message) {
        if (!expected.equals(actual)) {
            throw new ApiException(403, message);
        }
    }

    private Map<String, Object> ok(Object data) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", 0);
        body.put("message", "ok");
        body.put("data", data);
        return body;
    }
}
