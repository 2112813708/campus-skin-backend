package com.gk.study.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.gk.study.entity.AccessToken;
import com.gk.study.entity.RefreshToken;
import com.gk.study.entity.User;
import com.gk.study.mapper.AccessTokenMapper;
import com.gk.study.mapper.RefreshTokenMapper;
import com.gk.study.mapper.UserMapper;
import com.gk.study.service.AuthTokenService;
import com.gk.study.utils.TokenUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;

@Service
public class AuthTokenServiceImpl implements AuthTokenService {

    @Value("${auth.access-token-minutes:30}")
    private int accessTokenMinutes;

    @Value("${auth.refresh-token-days:7}")
    private int refreshTokenDays;

    @Autowired
    private AccessTokenMapper accessTokenMapper;

    @Autowired
    private RefreshTokenMapper refreshTokenMapper;

    @Autowired
    private UserMapper userMapper;

    @Override
    public String issueAccessToken(User user, HttpServletRequest request) {
        String rawToken = TokenUtils.randomToken(32);
        AccessToken accessToken = new AccessToken();
        accessToken.setUserId(Long.parseLong(user.getId()));
        accessToken.setTokenHash(TokenUtils.sha256(rawToken));
        accessToken.setExpireTime(LocalDateTime.now().plusMinutes(accessTokenMinutes));
        accessToken.setRevoked(0);
        accessToken.setDeviceInfo(deviceInfo(request));
        accessToken.setCreateTime(LocalDateTime.now());
        accessTokenMapper.insert(accessToken);
        return rawToken;
    }

    @Override
    public String issueRefreshToken(User user, HttpServletRequest request) {
        String rawToken = TokenUtils.randomToken(48);
        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setUserId(Long.parseLong(user.getId()));
        refreshToken.setTokenHash(TokenUtils.sha256(rawToken));
        refreshToken.setExpireTime(LocalDateTime.now().plusDays(refreshTokenDays));
        refreshToken.setRevoked(0);
        refreshToken.setDeviceInfo(deviceInfo(request));
        refreshToken.setCreateTime(LocalDateTime.now());
        refreshTokenMapper.insert(refreshToken);
        return rawToken;
    }

    @Override
    public User validateRefreshToken(String rawToken, String type) {
        if (rawToken == null || rawToken.isEmpty()) {
            return null;
        }
        QueryWrapper<RefreshToken> wrapper = new QueryWrapper<>();
        wrapper.eq("token_hash", TokenUtils.sha256(rawToken));
        RefreshToken refreshToken = refreshTokenMapper.selectOne(wrapper);
        if (refreshToken == null
                || refreshToken.getRevoked() == null
                || refreshToken.getRevoked() != 0
                || refreshToken.getExpireTime() == null
                || refreshToken.getExpireTime().isBefore(LocalDateTime.now())) {
            return null;
        }

        User user = userMapper.selectById(refreshToken.getUserId());
        if (user == null || !"0".equals(user.getStatus())) {
            return null;
        }
        boolean isAdmin = "admin".equalsIgnoreCase(type);
        if (isAdmin && !String.valueOf(User.AdminUser).equals(user.getRole())) {
            return null;
        }
        if (!isAdmin && !String.valueOf(User.NormalUser).equals(user.getRole())) {
            return null;
        }

        // Refresh Token 旋转：旧凭证使用后立即失效
        RefreshToken update = new RefreshToken();
        update.setId(refreshToken.getId());
        update.setRevoked(1);
        update.setLastUsedTime(LocalDateTime.now());
        refreshTokenMapper.updateById(update);
        return user;
    }

    @Override
    public void revokeAccessToken(String rawToken) {
        if (rawToken == null || rawToken.isEmpty()) {
            return;
        }
        UpdateWrapper<AccessToken> wrapper = new UpdateWrapper<>();
        wrapper.eq("token_hash", TokenUtils.sha256(rawToken)).set("revoked", 1);
        accessTokenMapper.update(null, wrapper);
    }

    @Override
    public void revokeRefreshToken(String rawToken) {
        if (rawToken == null || rawToken.isEmpty()) {
            return;
        }
        UpdateWrapper<RefreshToken> wrapper = new UpdateWrapper<>();
        wrapper.eq("token_hash", TokenUtils.sha256(rawToken)).set("revoked", 1);
        refreshTokenMapper.update(null, wrapper);
    }

    @Override
    public void revokeAllForUser(Long userId) {
        if (userId == null) {
            return;
        }
        UpdateWrapper<AccessToken> accessWrapper = new UpdateWrapper<>();
        accessWrapper.eq("user_id", userId).set("revoked", 1);
        accessTokenMapper.update(null, accessWrapper);

        UpdateWrapper<RefreshToken> refreshWrapper = new UpdateWrapper<>();
        refreshWrapper.eq("user_id", userId).set("revoked", 1);
        refreshTokenMapper.update(null, refreshWrapper);
    }

    private String deviceInfo(HttpServletRequest request) {
        String userAgent = request == null ? "" : request.getHeader("User-Agent");
        if (userAgent == null) {
            return "";
        }
        return userAgent.length() > 200 ? userAgent.substring(0, 200) : userAgent;
    }
}
