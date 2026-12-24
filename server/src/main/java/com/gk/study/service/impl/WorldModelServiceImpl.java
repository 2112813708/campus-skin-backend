package com.gk.study.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.gk.study.entity.EnvironmentData;
import com.gk.study.mapper.PhysicalDecisionMapper;
import com.gk.study.service.EnvironmentService;
import com.gk.study.service.WorldModelService;
import com.gk.study.entity.PhysicalDecision;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.text.SimpleDateFormat;

/**
 * Lightweight empirical environment world model.
 *
 * It estimates the next state from recent sensor deltas and the known effect
 * direction of a candidate actuator. Historical device decisions increase the
 * confidence score. This is deliberately auditable and does not pretend to be
 * a large-scale learned simulator.
 */
@Service
public class WorldModelServiceImpl implements WorldModelService {

    @Autowired
    private EnvironmentService environmentService;

    @Autowired
    private PhysicalDecisionMapper decisionMapper;

    @Override
    public Map<String, Object> predict(String deviceId, String actionType, int horizonMinutes) {
        String normalizedDeviceId = StringUtils.hasText(deviceId) ? deviceId.trim() : "stm32-01";
        int horizon = Math.max(5, Math.min(120, horizonMinutes <= 0 ? 30 : horizonMinutes));
        QueryWrapper<EnvironmentData> wrapper = new QueryWrapper<>();
        wrapper.eq("device_id", normalizedDeviceId).orderByDesc("id").last("limit 24");
        List<EnvironmentData> descending = environmentService.list(wrapper);
        List<EnvironmentData> rows = new ArrayList<>(descending == null
                ? Collections.emptyList() : descending);
        Collections.reverse(rows);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("没有可用于预测的环境数据");
        }

        double currentTemperature = number(rows.get(rows.size() - 1).getTemperature(), 25);
        double currentHumidity = number(rows.get(rows.size() - 1).getHumidity(), 50);
        double currentLight = number(rows.get(rows.size() - 1).getLight(), 300);
        double tempTrend = trend(rows, "temperature");
        double humidityTrend = trend(rows, "humidity");
        double lightTrend = trend(rows, "light");
        boolean fresh = isFresh(rows.get(rows.size() - 1).getCreateTime(), 30 * 60 * 1000L);
        int trendSteps = fresh ? Math.min(rows.size(), Math.max(2, horizon / 5)) : 0;

        String command = actionType == null ? "" : actionType.trim().toUpperCase();
        double predictedTemperature = currentTemperature + tempTrend * trendSteps;
        double predictedHumidity = currentHumidity + humidityTrend * trendSteps;
        double predictedLight = currentLight + lightTrend * trendSteps;
        String actionEffect = "保持当前趋势";

        if ("HUMIDIFIER_ON".equals(command)) {
            predictedHumidity += 8.0;
            actionEffect = "加湿器预计提升湿度 5%-10%";
        } else if ("FAN_ON".equals(command)) {
            predictedTemperature -= 1.6;
            actionEffect = "通风预计降低温度 1-2.5°C";
        } else if ("LIGHT_ON".equals(command)) {
            predictedLight += 180;
            actionEffect = "补光预计提升光照 150-220 lux";
        }

        int similarActions = 0;
        if (StringUtils.hasText(command)) {
            QueryWrapper<PhysicalDecision> decisionWrapper = new QueryWrapper<>();
            decisionWrapper.eq("device_id", normalizedDeviceId)
                    .eq("action_type", command)
                    .in("status", "COMPLETED", "EXECUTED", "ACKED");
            Long count = decisionMapper.selectCount(decisionWrapper);
            similarActions = count == null ? 0 : count.intValue();
        }

        double confidence = Math.min(0.93,
                0.48 + Math.min(rows.size(), 20) * 0.015 + Math.min(similarActions, 8) * 0.012);
        if (!fresh) {
            confidence = Math.max(0.45, confidence - 0.14);
        }
        Map<String, Object> current = values(currentTemperature, currentHumidity, currentLight);
        Map<String, Object> predicted = values(predictedTemperature, predictedHumidity, predictedLight);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("model", "env-state-v1");
        result.put("deviceId", normalizedDeviceId);
        result.put("actionType", StringUtils.hasText(command) ? command : null);
        result.put("horizonMinutes", horizon);
        result.put("current", current);
        result.put("predicted", predicted);
        result.put("confidence", round(confidence));
        result.put("sampleCount", rows.size());
        result.put("similarActionCount", similarActions);
        result.put("dataFresh", fresh);
        result.put("lastDataTime", rows.get(rows.size() - 1).getCreateTime());
        result.put("actionEffect", actionEffect);
        result.put("basis", "最近环境序列趋势 + 动作方向先验 + 历史动作样本");
        result.put("disclaimer", "预测用于辅助决策，执行后仍需以设备实际上报数据核验。");
        return result;
    }

    private double trend(List<EnvironmentData> rows, String field) {
        if (rows.size() < 2) {
            return 0;
        }
        int sample = Math.min(rows.size(), 8);
        double first = number(get(rows.get(rows.size() - sample), field), 0);
        double last = number(get(rows.get(rows.size() - 1), field), 0);
        return (last - first) / sample;
    }

    private boolean isFresh(String value, long maxAgeMillis) {
        if (!StringUtils.hasText(value)) {
            return false;
        }
        try {
            Date date = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse(value);
            return date != null && System.currentTimeMillis() - date.getTime() <= maxAgeMillis;
        } catch (Exception e) {
            return false;
        }
    }

    private String get(EnvironmentData data, String field) {
        if ("temperature".equals(field)) return data.getTemperature();
        if ("humidity".equals(field)) return data.getHumidity();
        return data.getLight();
    }

    private double number(String value, double fallback) {
        try {
            return Double.parseDouble(value);
        } catch (Exception e) {
            return fallback;
        }
    }

    private Map<String, Object> values(double temperature, double humidity, double light) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("temperature", round(temperature));
        values.put("humidity", round(humidity));
        values.put("light", Math.round(light));
        return values;
    }

    private double round(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }
}
