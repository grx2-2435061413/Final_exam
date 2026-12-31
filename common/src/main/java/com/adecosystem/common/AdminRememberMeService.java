package com.adecosystem.common;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

public class AdminRememberMeService {

    private final RememberMeService delegate;

    public AdminRememberMeService(String cookieName, String secret, int days) {
        this.delegate = new RememberMeService(cookieName, secret, days);
    }

    public void issue(HttpServletResponse response, String adminId) {
        delegate.issue(response, adminId);
    }

    public String resolve(HttpServletRequest request) {
        return delegate.resolve(request);
    }

    public void clear(HttpServletResponse response) {
        delegate.clear(response);
    }
}
