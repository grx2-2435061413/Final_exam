package com.adecosystem.passport;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.adecosystem.common.ApiException;

@Component
public class PassportSettings {

    private final Map<String, ClientInfo> clients = new LinkedHashMap<>();

    public PassportSettings(
            @Value("${app.clients.shop.secret}") String shopSecret,
            @Value("${app.clients.shop.callback-url}") String shopCallback,
            @Value("${app.clients.shop.site-base}") String shopBase,
            @Value("${app.clients.news.secret}") String newsSecret,
            @Value("${app.clients.news.callback-url}") String newsCallback,
            @Value("${app.clients.news.site-base}") String newsBase,
            @Value("${app.clients.video.secret}") String videoSecret,
            @Value("${app.clients.video.callback-url}") String videoCallback,
            @Value("${app.clients.video.site-base}") String videoBase) {
        clients.put("shop", new ClientInfo("shop", shopSecret, shopCallback, shopBase));
        clients.put("news", new ClientInfo("news", newsSecret, newsCallback, newsBase));
        clients.put("video", new ClientInfo("video", videoSecret, videoCallback, videoBase));
    }

    public ClientInfo requireClient(String client) {
        ClientInfo info = clients.get(client);
        if (info == null) {
            throw new ApiException("未知的接入站点");
        }
        return info;
    }

    public boolean isAllowedReturnUrl(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        for (ClientInfo client : clients.values()) {
            if (url.equals(client.getSiteBase()) || url.startsWith(client.getSiteBase() + "/")) {
                return true;
            }
        }
        return false;
    }

    public static class ClientInfo {
        private final String id;
        private final String secret;
        private final String callbackUrl;
        private final String siteBase;

        public ClientInfo(String id, String secret, String callbackUrl, String siteBase) {
            this.id = id;
            this.secret = secret;
            this.callbackUrl = callbackUrl;
            this.siteBase = siteBase;
        }

        public String getId() {
            return id;
        }

        public String getSecret() {
            return secret;
        }

        public String getCallbackUrl() {
            return callbackUrl;
        }

        public String getSiteBase() {
            return siteBase;
        }
    }
}
