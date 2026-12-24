package com.gk.study.service;

import java.util.List;
import java.util.Map;

public interface OrderLogisticsService {
    void recordEvent(Long orderId, String eventType, String description, Long operatorId);

    void ship(Long orderId, String logisticsCompany, String trackingNo, Long operatorId);

    void markReceived(Long orderId);

    List<Map<String, Object>> listByOrder(Long orderId);
}
