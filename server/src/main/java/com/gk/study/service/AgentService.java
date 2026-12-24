package com.gk.study.service;

import java.util.Map;

public interface AgentService {
    Map<String, Object> chat(Map<String, Object> body, String userToken, String adminToken);

    Map<String, Object> confirmAction(String actionId, String adminToken, String userToken);

    Map<String, Object> health();
}
