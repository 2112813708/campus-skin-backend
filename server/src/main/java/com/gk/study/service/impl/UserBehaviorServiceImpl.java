package com.gk.study.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.gk.study.entity.UserBehaviorEvent;
import com.gk.study.mapper.UserBehaviorEventMapper;
import com.gk.study.service.UserBehaviorService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class UserBehaviorServiceImpl
        extends ServiceImpl<UserBehaviorEventMapper, UserBehaviorEvent>
        implements UserBehaviorService {

    private static final Set<String> EVENT_TYPES = new HashSet<>(Arrays.asList(
            "view", "search", "suggest", "collect", "uncollect", "cart_add", "cart_remove",
            "order_create", "pay", "comment", "skin_analyze", "appointment_create",
            "recommend_click", "recommend_cart", "recommend_purchase", "device_context"
    ));

    @Override
    public void record(Long userId, String anonymousId, String eventType, Long thingId,
                       String scene, String source, String metadata) {
        String normalized = normalizeEventType(eventType);
        if (normalized == null || (userId == null && !StringUtils.hasText(anonymousId))) {
            return;
        }
        UserBehaviorEvent event = new UserBehaviorEvent();
        event.setUserId(userId);
        event.setAnonymousId(limit(anonymousId, 64));
        event.setEventType(normalized);
        event.setThingId(thingId);
        event.setScene(limit(scene, 32));
        event.setSource(limit(source, 32));
        event.setRequestId(UUID.randomUUID().toString().replace("-", ""));
        event.setMetadata(limit(metadata, 1000));
        event.setEventTime(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
        baseMapper.insert(event);
    }

    @Override
    public List<UserBehaviorEvent> listRecent(Long userId, String anonymousId, int limit) {
        int size = Math.max(1, Math.min(limit, 200));
        QueryWrapper<UserBehaviorEvent> wrapper = new QueryWrapper<>();
        if (userId != null) {
            wrapper.eq("user_id", userId);
        } else if (StringUtils.hasText(anonymousId)) {
            wrapper.eq("anonymous_id", anonymousId);
        } else {
            return java.util.Collections.emptyList();
        }
        wrapper.orderByDesc("id").last("limit " + size);
        return baseMapper.selectList(wrapper);
    }

    private String normalizeEventType(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String normalized = value.trim().toLowerCase();
        return EVENT_TYPES.contains(normalized) ? normalized : null;
    }

    private String limit(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
