package com.adecosystem.adhub;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.adecosystem.common.ApiException;

@RestController
@RequestMapping("/openapi/media")
public class MediaApiController {

    private final AdHubManagementService service;

    public MediaApiController(AdHubManagementService service) {
        this.service = service;
    }

    @GetMapping("/stats")
    public Map<String, Object> stats(@RequestAttribute("memberId") String memberId,
                                     @RequestAttribute("memberType") String memberType) {
        if (!"MEDIA".equals(memberType)) {
            throw new ApiException(403, "只有媒体会员可以查看广告收入");
        }
        Map<String, Object> data = service.publisherStats(memberId);
        data.put("trend", service.publisherTrend(memberId));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", 0);
        body.put("message", "ok");
        body.put("data", data);
        return body;
    }
}
