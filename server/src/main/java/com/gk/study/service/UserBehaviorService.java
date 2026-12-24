package com.gk.study.service;

import com.gk.study.entity.UserBehaviorEvent;

import java.util.List;

public interface UserBehaviorService {
    void record(Long userId, String anonymousId, String eventType, Long thingId,
                String scene, String source, String metadata);

    List<UserBehaviorEvent> listRecent(Long userId, String anonymousId, int limit);
}
