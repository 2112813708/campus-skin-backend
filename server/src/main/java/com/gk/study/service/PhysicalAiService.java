package com.gk.study.service;

import com.gk.study.entity.Device;

import java.util.List;
import java.util.Map;

public interface PhysicalAiService {
    Map<String, Object> register(Map<String, Object> body, String bootstrapSecret);

    void verify(Device device, Long timestamp, String nonce, String signature, String canonical);

    Device getDevice(String deviceId);

    Map<String, Object> heartbeat(Device device, Long timestamp, String nonce,
                                  String signature, String firmwareVersion, String ipAddress,
                                  String payload);

    Map<String, Object> uploadEnvironment(Device device, Long timestamp, String nonce,
                                          String signature, double temperature, double humidity,
                                          double light, boolean occupancy, String payload);

    Map<String, Object> pendingActions(Device device, Long timestamp, String nonce, String signature);

    Map<String, Object> ackAction(Device device, Long timestamp, String nonce, String signature,
                                  Long actionId, String status, String resultPayload);

    Map<String, Object> createManualAction(String commandType, String reason, Long requestedBy);

    Map<String, Object> overview();

    List<Map<String, Object>> decisions(int limit);

    Map<String, Object> simulate(Map<String, Object> body, Long requestedBy);
}
