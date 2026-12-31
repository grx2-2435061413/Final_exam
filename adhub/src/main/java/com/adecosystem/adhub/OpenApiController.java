package com.adecosystem.adhub;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/openapi")
public class OpenApiController {

    private final OpenApiService openApiService;
    private final AdDeliveryService adDeliveryService;

    public OpenApiController(OpenApiService openApiService, AdDeliveryService adDeliveryService) {
        this.openApiService = openApiService;
        this.adDeliveryService = adDeliveryService;
    }

    @PostMapping("/behavior/events")
    public Map<String, Object> behavior(@RequestAttribute("memberId") String memberId,
                                        @RequestAttribute("memberType") String memberType,
                                        @RequestBody Map<String, Object> body) {
        return ok(openApiService.behavior(memberId, memberType, body));
    }

    @PostMapping("/slots/sync")
    public Map<String, Object> syncSlot(@RequestAttribute("memberId") String memberId,
                                        @RequestAttribute("memberType") String memberType,
                                        @RequestBody Map<String, Object> body) {
        return ok(openApiService.syncSlot(memberId, memberType, body));
    }

    @PostMapping("/ads/request")
    public Map<String, Object> requestAd(@RequestAttribute("memberId") String memberId,
                                         @RequestAttribute("memberType") String memberType,
                                         @RequestBody Map<String, Object> body) {
        return ok(adDeliveryService.requestAd(memberId, memberType, body));
    }

    @PostMapping("/ads/events")
    public Map<String, Object> event(@RequestAttribute("memberId") String memberId,
                                     @RequestAttribute("memberType") String memberType,
                                     @RequestBody Map<String, Object> body) {
        return ok(adDeliveryService.reportEvent(memberId, memberType, body));
    }

    private Map<String, Object> ok(Object data) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", 0);
        body.put("message", "ok");
        body.put("data", data);
        return body;
    }
}
