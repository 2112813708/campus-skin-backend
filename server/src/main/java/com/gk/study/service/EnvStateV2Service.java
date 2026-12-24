package com.gk.study.service;

import java.util.Map;

public interface EnvStateV2Service {
    Map<String, Object> train();

    Map<String, Object> status();

    Map<String, Object> predict(String deviceId, String actionType, Boolean occupancy);

    Map<String, Object> plan(String deviceId, Boolean occupancy);
}
