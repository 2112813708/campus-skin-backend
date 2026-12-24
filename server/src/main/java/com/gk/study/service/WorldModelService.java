package com.gk.study.service;

import java.util.Map;

public interface WorldModelService {
    Map<String, Object> predict(String deviceId, String actionType, int horizonMinutes);
}
