package com.gk.study.service;

import com.gk.study.entity.SkinReport;
import com.gk.study.entity.Thing;

import java.util.List;
import java.util.Map;

public interface RecommendationService {
    Map<String, Object> recommend(Long userId, String anonymousId, String scene, int limit,
                                  boolean recordExposure);

    Map<String, Object> recommendForSkin(Long userId, SkinReport report, int limit);

    void feedback(String requestId, Long thingId, String eventType, double reward);
}
