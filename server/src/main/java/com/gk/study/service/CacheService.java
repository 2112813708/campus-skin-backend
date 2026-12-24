package com.gk.study.service;

import com.google.gson.Gson;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Service
public class CacheService {

    private static final Gson GSON = new Gson();

    @Autowired(required = false)
    private StringRedisTemplate redisTemplate;

    @Value("${app.cache.enabled:true}")
    private boolean enabled;

    public <T> T get(String key, Class<T> type) {
        if (!enabled || redisTemplate == null) {
            return null;
        }
        try {
            String value = redisTemplate.opsForValue().get(key);
            return value == null ? null : GSON.fromJson(value, type);
        } catch (Exception e) {
            return null;
        }
    }

    public void put(String key, Object value, long minutes) {
        if (!enabled || redisTemplate == null || value == null) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(key, GSON.toJson(value), minutes, TimeUnit.MINUTES);
        } catch (Exception ignored) {
        }
    }

    public void evict(String key) {
        if (!enabled || redisTemplate == null || key == null) {
            return;
        }
        try {
            redisTemplate.delete(key);
        } catch (Exception ignored) {
        }
    }
}
