package com.gk.study.service;

import com.gk.study.entity.User;

import javax.servlet.http.HttpServletRequest;

public interface AuthTokenService {
    String issueAccessToken(User user, HttpServletRequest request);

    String issueRefreshToken(User user, HttpServletRequest request);

    User validateRefreshToken(String rawToken, String type);

    void revokeAccessToken(String rawToken);

    void revokeRefreshToken(String rawToken);

    void revokeAllForUser(Long userId);
}
