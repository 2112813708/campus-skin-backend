package com.gk.study.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gk.study.entity.Device;
import com.gk.study.entity.DeviceAction;
import com.gk.study.entity.EnvironmentData;
import com.gk.study.entity.PhysicalDecision;
import com.gk.study.mapper.DeviceActionMapper;
import com.gk.study.mapper.DeviceMapper;
import com.gk.study.mapper.PhysicalDecisionMapper;
import com.gk.study.service.EnvironmentService;
import com.gk.study.service.PhysicalAiService;
import com.gk.study.utils.DeviceAuthUtils;
import com.gk.study.utils.TokenUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PhysicalAiServiceImpl implements PhysicalAiService {

    private static final long MAX_SIGN_TIME_SKEW_MS = 5 * 60 * 1000L;
    @Autowired
    private DeviceMapper deviceMapper;

    @Autowired
    private DeviceActionMapper actionMapper;

    @Autowired
    private PhysicalDecisionMapper decisionMapper;

    @Autowired
    private EnvironmentService environmentService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /** 同一动作的冷却分钟数。演示时可通过配置调小，避免"刚演示完就点不动"。 */
    @Value("${device.action-cooldown-minutes:10}")
    private int actionCooldownMinutes;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Scheduled(fixedDelay = 60000L, initialDelay = 45000L)
    @Transactional(rollbackFor = Exception.class)
    public void timeoutStaleActionsAndDevices() {
        jdbcTemplate.update(
                "update b_device_action set status='FAILED',result_payload='设备未在有效期内确认动作'," +
                        "ack_time=now(),update_time=now() where status in ('PENDING','SENT') and expires_at < now()");
        jdbcTemplate.update(
                "update b_physical_decision d set d.status='EXPIRED',d.actual_effect='设备执行超时'," +
                        "d.completed_time=now(),d.update_time=now() " +
                        "where d.status='PENDING' and exists (" +
                        "select 1 from b_device_action a where a.decision_id=d.id and a.status='FAILED')");
        jdbcTemplate.update(
                "update b_device set status='OFFLINE',update_time=now() " +
                        "where status='ONLINE' and (last_seen_time is null " +
                        "or last_seen_time < date_sub(now(), interval 5 minute))");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> register(Map<String, Object> body, String bootstrapSecret) {
        if (!StringUtils.hasText(bootstrapSecret)) {
            throw new IllegalArgumentException("缺少设备注册引导密钥");
        }
        String deviceId = value(body, "deviceId");
        if (!StringUtils.hasText(deviceId)) {
            throw new IllegalArgumentException("deviceId 不能为空");
        }
        Device existing = getDevice(deviceId);
        if (existing != null) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("deviceId", existing.getDeviceId());
            result.put("registered", false);
            result.put("message", "设备已存在，未重复下发密钥");
            return result;
        }

        String secret = TokenUtils.randomToken(24);
        Device device = new Device();
        device.setDeviceId(deviceId);
        device.setDeviceName(defaultValue(value(body, "deviceName"), "未命名设备"));
        device.setLocation(value(body, "location"));
        device.setDeviceSecret(secret);
        device.setFirmwareVersion(value(body, "firmwareVersion"));
        device.setStatus("OFFLINE");
        device.setCapabilities(value(body, "capabilities"));
        device.setCreateTime(now());
        device.setUpdateTime(now());
        deviceMapper.insert(device);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("deviceId", deviceId);
        result.put("deviceSecret", secret);
        result.put("registered", true);
        result.put("message", "设备注册成功，请立即保存 deviceSecret");
        return result;
    }

    @Override
    public void verify(Device device, Long timestamp, String nonce, String signature, String canonical) {
        if (device == null) {
            throw new IllegalArgumentException("设备未注册");
        }
        if (!DeviceAuthUtils.timestampValid(timestamp, MAX_SIGN_TIME_SKEW_MS)) {
            throw new IllegalArgumentException("设备时间戳无效或已过期");
        }
        if (!StringUtils.hasText(nonce) || !StringUtils.hasText(signature)) {
            throw new IllegalArgumentException("设备签名参数不完整");
        }
        if (!DeviceAuthUtils.verify(device.getDeviceSecret(), signature, canonical)) {
            throw new IllegalArgumentException("设备签名校验失败");
        }
        try {
            jdbcTemplate.update(
                    "insert into b_device_nonce(device_id,nonce,create_time) values(?,?,now())",
                    device.getDeviceId(), nonce);
        } catch (Exception e) {
            throw new IllegalArgumentException("设备 nonce 已被使用");
        }
        jdbcTemplate.update(
                "delete from b_device_nonce where create_time < date_sub(now(), interval 1 day)");
    }

    @Override
    public Device getDevice(String deviceId) {
        if (!StringUtils.hasText(deviceId)) {
            return null;
        }
        QueryWrapper<Device> wrapper = new QueryWrapper<>();
        wrapper.eq("device_id", deviceId).last("limit 1");
        return deviceMapper.selectOne(wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> heartbeat(Device device, Long timestamp, String nonce,
                                         String signature, String firmwareVersion,
                                         String ipAddress, String payload) {
        String canonical = canonical("heartbeat", device.getDeviceId(), timestamp, nonce, firmwareVersion);
        verify(device, timestamp, nonce, signature, canonical);

        String time = now();
        jdbcTemplate.update(
                "insert into b_device_heartbeat(device_id,firmware_version,ip_address,payload,create_time) " +
                        "values(?,?,?,?,?)",
                device.getDeviceId(), firmwareVersion, ipAddress, limit(payload, 1000), time);
        jdbcTemplate.update(
                "update b_device set status='ONLINE',last_seen_time=?,firmware_version=coalesce(?,firmware_version),update_time=? " +
                        "where device_id=?",
                time, firmwareVersion, time, device.getDeviceId());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "OK");
        result.put("deviceId", device.getDeviceId());
        result.put("serverTime", System.currentTimeMillis());
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> uploadEnvironment(Device device, Long timestamp, String nonce,
                                                 String signature, double temperature,
                                                 double humidity, double light, boolean occupancy,
                                                 String payload) {
        String canonical = canonical("environment", device.getDeviceId(), timestamp, nonce,
                temperature, humidity, light, occupancy);
        verify(device, timestamp, nonce, signature, canonical);
        validateEnvironment(temperature, humidity, light);

        EnvironmentData data = new EnvironmentData();
        data.setDeviceId(device.getDeviceId());
        data.setTemperature(format(temperature));
        data.setHumidity(format(humidity));
        data.setLight(String.valueOf(Math.round(light)));
        data.setCreateTime(now());
        environmentService.save(data);
        jdbcTemplate.update(
                "update b_device set status='ONLINE',last_seen_time=?,update_time=? where device_id=?",
                data.getCreateTime(), data.getCreateTime(), device.getDeviceId());

        completePendingEffects(device.getDeviceId(), temperature, humidity, light);
        Map<String, Object> evaluation = evaluate(device, temperature, humidity, light,
                occupancy, null, false, "DEVICE_UPLOAD");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("accepted", true);
        result.put("environment", data);
        result.put("evaluation", evaluation);
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> pendingActions(Device device, Long timestamp, String nonce, String signature) {
        String canonical = canonical("pending", device.getDeviceId(), timestamp, nonce);
        verify(device, timestamp, nonce, signature, canonical);
        QueryWrapper<DeviceAction> wrapper = new QueryWrapper<>();
        wrapper.eq("device_id", device.getDeviceId())
                .in("status", "PENDING", "SENT")
                .gt("expires_at", now())
                .orderByAsc("id")
                .last("limit 10");
        List<DeviceAction> actions = actionMapper.selectList(wrapper);
        for (DeviceAction action : actions) {
            if ("PENDING".equals(action.getStatus())) {
                action.setStatus("SENT");
                action.setSentTime(now());
                action.setUpdateTime(now());
                actionMapper.updateById(action);
            }
        }
        jdbcTemplate.update(
                "update b_device set status='ONLINE',last_seen_time=?,update_time=? where device_id=?",
                now(), now(), device.getDeviceId());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("deviceId", device.getDeviceId());
        result.put("actions", actions);
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> ackAction(Device device, Long timestamp, String nonce, String signature,
                                         Long actionId, String status, String resultPayload) {
        String canonical = canonical("ack", device.getDeviceId(), timestamp, nonce, actionId, status);
        verify(device, timestamp, nonce, signature, canonical);
        return ackInternal(device.getDeviceId(), actionId, status, resultPayload);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createManualAction(String commandType, String reason, Long requestedBy) {
        String normalized = commandType == null ? "" : commandType.trim().toUpperCase();
        if (!"HUMIDIFIER_ON".equals(normalized)
                && !"FAN_ON".equals(normalized)
                && !"LIGHT_ON".equals(normalized)) {
            throw new IllegalArgumentException("不支持的设备动作");
        }
        Device device = getDevice("stm32-01");
        if (device == null) {
            device = deviceMapper.selectOne(new QueryWrapper<Device>().orderByAsc("id").last("limit 1"));
        }
        if (device == null) {
            throw new IllegalArgumentException("没有可用设备");
        }
        if (inCooldown(device.getDeviceId(), normalized)) {
            throw new IllegalArgumentException("同一设备动作仍在冷却期内");
        }

        QueryWrapper<EnvironmentData> envWrapper = new QueryWrapper<>();
        envWrapper.orderByDesc("id").last("limit 1");
        EnvironmentData latest = environmentService.getOne(envWrapper);
        double temperature = latest == null ? 25.0 : doubleValue(latest.getTemperature(), 25.0);
        double humidity = latest == null ? 50.0 : doubleValue(latest.getHumidity(), 50.0);
        double light = latest == null ? 300.0 : doubleValue(latest.getLight(), 300.0);

        ActionRule rule = new ActionRule();
        rule.actionType = normalized;
        rule.ruleCode = "AGENT_MANUAL";
        rule.triggerType = "AGENT_COMMAND";
        rule.triggerValue = StringUtils.hasText(reason) ? limit(reason, 240) : "智能体收到设备控制指令";
        if ("HUMIDIFIER_ON".equals(normalized)) {
            rule.actionPayload = "{\"durationSeconds\":600,\"targetHumidity\":50}";
            rule.expectedEffect = "预计将湿度提升 5%-10%，并在下一次设备上报时核验";
        } else if ("FAN_ON".equals(normalized)) {
            rule.actionPayload = "{\"durationSeconds\":300,\"targetTemperature\":26}";
            rule.expectedEffect = "预计将温度降低 1-3°C，并在下一次设备上报时核验";
        } else {
            rule.actionPayload = "{\"brightness\":70,\"targetLight\":400}";
            rule.expectedEffect = "预计将光照提升至 350-450 lux，并在下一次设备上报时核验";
        }
        rule.explanation = "智能体通过受控工具提交设备动作，等待管理员确认";

        PhysicalDecision decision = new PhysicalDecision();
        decision.setDecisionNo("PAD" + System.currentTimeMillis()
                + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase());
        decision.setDeviceId(device.getDeviceId());
        decision.setTriggerType(rule.triggerType);
        decision.setTriggerValue(rule.triggerValue);
        decision.setContextJson(json(context(temperature, humidity, light, true)));
        decision.setRuleCode(rule.ruleCode);
        decision.setActionType(rule.actionType);
        decision.setActionPayload(rule.actionPayload);
        decision.setExpectedEffect(rule.expectedEffect);
        decision.setStatus("PENDING");
        decision.setConfidence(BigDecimal.valueOf(0.80));
        decision.setBaselineTemperature(BigDecimal.valueOf(temperature));
        decision.setBaselineHumidity(BigDecimal.valueOf(humidity));
        decision.setBaselineLight(BigDecimal.valueOf(light));
        decision.setCreateTime(now());
        decision.setUpdateTime(now());
        decisionMapper.insert(decision);

        DeviceAction action = new DeviceAction();
        action.setDecisionId(decision.getId());
        action.setDeviceId(device.getDeviceId());
        action.setCommandType(rule.actionType);
        action.setCommandPayload(rule.actionPayload);
        action.setStatus("PENDING");
        action.setReason(rule.triggerValue);
        action.setRequestedBy(requestedBy);
        action.setExpiresAt(futureTime(30));
        action.setCreateTime(now());
        action.setUpdateTime(now());
        actionMapper.insert(action);

        decision.setLatestAction(action);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("accepted", true);
        result.put("deviceOnline", "ONLINE".equals(device.getStatus()));
        result.put("message", "动作已进入设备队列，设备上线后会按有效期领取");
        result.put("decision", decision);
        result.put("action", action);
        return result;
    }

    @Override
    public Map<String, Object> overview() {
        Map<String, Object> result = new LinkedHashMap<>();
        Device device = getDevice("stm32-01");
        if (device == null) {
            device = deviceMapper.selectOne(new QueryWrapper<Device>().orderByAsc("id").last("limit 1"));
        }
        QueryWrapper<EnvironmentData> envWrapper = new QueryWrapper<>();
        envWrapper.orderByDesc("id").last("limit 1");
        EnvironmentData latestEnvironment = environmentService.getOne(envWrapper);

        QueryWrapper<PhysicalDecision> decisionWrapper = new QueryWrapper<>();
        decisionWrapper.orderByDesc("id").last("limit 10");
        List<PhysicalDecision> decisionList = decisionMapper.selectList(decisionWrapper);
        attachActions(decisionList);

        QueryWrapper<DeviceAction> actionWrapper = new QueryWrapper<>();
        actionWrapper.orderByDesc("id").last("limit 10");
        List<DeviceAction> actionList = actionMapper.selectList(actionWrapper);

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("deviceOnline", device != null && "ONLINE".equals(device.getStatus()));
        metrics.put("decisionCount", count("b_physical_decision", null));
        metrics.put("actionSuccessCount", count("b_device_action", "status='ACKED'"));
        metrics.put("actionFailedCount", count("b_device_action", "status='FAILED'"));

        if (device != null) {
            // 设备概览属于只读展示，绝不返回设备密钥。
            device.setDeviceSecret(null);
        }
        result.put("device", device);
        result.put("latestEnvironment", latestEnvironment);
        result.put("decisions", decisionList);
        result.put("actions", actionList);
        result.put("metrics", metrics);
        result.put("softwareClosedLoop", true);
        result.put("hardwareConnected", device != null && !"software-simulator-v1".equals(device.getFirmwareVersion()));
        return result;
    }

    @Override
    public List<Map<String, Object>> decisions(int limit) {
        int size = Math.max(1, Math.min(limit, 100));
        return jdbcTemplate.queryForList(
                "select d.*,a.id as action_id,a.status as action_status,a.result_payload " +
                        "from b_physical_decision d left join b_device_action a on a.decision_id=d.id " +
                        "order by d.id desc limit " + size);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> simulate(Map<String, Object> body, Long requestedBy) {
        Device device = getDevice(value(body, "deviceId"));
        if (device == null) {
            device = getDevice("stm32-01");
        }
        if (device == null) {
            throw new IllegalArgumentException("没有可用设备，请先注册虚拟设备");
        }
        double temperature = doubleValue(body.get("temperature"), 25.0);
        double humidity = doubleValue(body.get("humidity"), 37.0);
        double light = doubleValue(body.get("light"), 220.0);
        boolean occupancy = booleanValue(body.get("occupancy"), true);
        String time = now();

        EnvironmentData data = new EnvironmentData();
        data.setDeviceId(device.getDeviceId());
        data.setTemperature(format(temperature));
        data.setHumidity(format(humidity));
        data.setLight(String.valueOf(Math.round(light)));
        data.setCreateTime(time);
        environmentService.save(data);
        jdbcTemplate.update(
                "update b_device set status='ONLINE',last_seen_time=?,update_time=? where device_id=?",
                time, time, device.getDeviceId());

        completePendingEffects(device.getDeviceId(), temperature, humidity, light);
        Map<String, Object> evaluation = evaluate(device, temperature, humidity, light,
                occupancy, requestedBy, true, "ADMIN_SIMULATION");
        evaluation.put("simulatedEnvironment", data);
        evaluation.put("mode", "software-simulator");
        return evaluation;
    }

    private Map<String, Object> evaluate(Device device, double temperature, double humidity,
                                         double light, boolean occupancy, Long requestedBy,
                                         boolean autoAck, String source) {
        ActionRule rule = chooseRule(temperature, humidity, light, occupancy);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("evaluated", true);
        result.put("source", source);
        result.put("context", context(temperature, humidity, light, occupancy));
        if (rule == null) {
            result.put("actionCreated", false);
            result.put("message", "当前环境未触发动作规则");
            return result;
        }
        if (inCooldown(device.getDeviceId(), rule.actionType)) {
            result.put("actionCreated", false);
            result.put("message", "动作处于冷却期，避免频繁开关");
            result.put("ruleCode", rule.ruleCode);
            return result;
        }

        PhysicalDecision decision = new PhysicalDecision();
        decision.setDecisionNo("PAD" + System.currentTimeMillis()
                + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase());
        decision.setDeviceId(device.getDeviceId());
        decision.setTriggerType(rule.triggerType);
        decision.setTriggerValue(rule.triggerValue);
        decision.setContextJson(json(context(temperature, humidity, light, occupancy)));
        decision.setRuleCode(rule.ruleCode);
        decision.setActionType(rule.actionType);
        decision.setActionPayload(rule.actionPayload);
        decision.setExpectedEffect(rule.expectedEffect);
        decision.setStatus("PENDING");
        decision.setConfidence(BigDecimal.valueOf(0.82));
        decision.setBaselineTemperature(BigDecimal.valueOf(temperature));
        decision.setBaselineHumidity(BigDecimal.valueOf(humidity));
        decision.setBaselineLight(BigDecimal.valueOf(light));
        decision.setCreateTime(now());
        decision.setUpdateTime(now());
        decisionMapper.insert(decision);

        DeviceAction action = new DeviceAction();
        action.setDecisionId(decision.getId());
        action.setDeviceId(device.getDeviceId());
        action.setCommandType(rule.actionType);
        action.setCommandPayload(rule.actionPayload);
        action.setStatus("PENDING");
        action.setReason(rule.triggerValue);
        action.setRequestedBy(requestedBy);
        action.setExpiresAt(futureTime(5));
        action.setCreateTime(now());
        action.setUpdateTime(now());
        actionMapper.insert(action);

        if (autoAck) {
            ackInternal(device.getDeviceId(), action.getId(), "ACKED",
                    "{\"source\":\"software-simulator\",\"message\":\"模拟执行成功\"}");
            action = actionMapper.selectById(action.getId());
            decision = decisionMapper.selectById(decision.getId());
        }
        decision.setLatestAction(action);
        result.put("actionCreated", true);
        result.put("decision", decision);
        result.put("action", action);
        result.put("explanation", rule.explanation);
        return result;
    }

    private Map<String, Object> ackInternal(String deviceId, Long actionId, String status, String resultPayload) {
        DeviceAction action = actionMapper.selectById(actionId);
        if (action == null || !deviceId.equals(action.getDeviceId())) {
            throw new IllegalArgumentException("动作不存在或不属于当前设备");
        }
        if ("ACKED".equals(action.getStatus()) || "FAILED".equals(action.getStatus())) {
            return actionResult(action);
        }
        String normalized = "SUCCESS".equalsIgnoreCase(status) ? "ACKED"
                : "ACKED".equalsIgnoreCase(status) ? "ACKED" : "FAILED";
        action.setStatus(normalized);
        action.setResultPayload(limit(resultPayload, 1000));
        action.setAckTime(now());
        action.setUpdateTime(now());
        actionMapper.updateById(action);

        PhysicalDecision decision = decisionMapper.selectById(action.getDecisionId());
        if (decision != null) {
            decision.setStatus("ACKED".equals(normalized) ? "EXECUTED" : "FAILED");
            decision.setEffectStartTime("ACKED".equals(normalized) ? now() : null);
            decision.setActualEffect("ACKED".equals(normalized)
                    ? "动作已执行，等待下一次环境数据评估实际效果"
                    : "设备执行失败");
            decision.setUpdateTime(now());
            decisionMapper.updateById(decision);
        }
        return actionResult(action);
    }

    private void completePendingEffects(String deviceId, double temperature, double humidity, double light) {
        QueryWrapper<PhysicalDecision> wrapper = new QueryWrapper<>();
        wrapper.eq("device_id", deviceId)
                .in("status", "EXECUTED", "ACKED")
                .isNotNull("effect_start_time")
                .orderByDesc("id")
                .last("limit 3");
        List<PhysicalDecision> decisions = decisionMapper.selectList(wrapper);
        for (PhysicalDecision decision : decisions) {
            decision.setActualEffect(describeEffect(decision, temperature, humidity, light));
            decision.setStatus("COMPLETED");
            decision.setCompletedTime(now());
            decision.setUpdateTime(now());
            decisionMapper.updateById(decision);
        }
    }

    /**
     * 只针对该动作真正影响的指标判断效果是否达标，避免把三个指标混在一起让人看不懂。
     */
    private String describeEffect(PhysicalDecision decision, double temperature,
                                  double humidity, double light) {
        String actionType = decision.getActionType() == null ? "" : decision.getActionType();
        if (actionType.contains("HUMIDIFIER") && decision.getBaselineHumidity() != null) {
            double before = decision.getBaselineHumidity().doubleValue();
            double delta = humidity - before;
            return "湿度 " + format(before) + "% → " + format(humidity) + "%（"
                    + (delta >= 0 ? "+" : "") + format(delta) + "%），"
                    + (delta >= 2.0 ? "达到预期加湿目标" : "湿度提升不明显，可考虑延长加湿时间");
        }
        if (actionType.contains("FAN") && decision.getBaselineTemperature() != null) {
            double before = decision.getBaselineTemperature().doubleValue();
            double delta = before - temperature;
            return "温度 " + format(before) + "°C → " + format(temperature) + "°C（"
                    + (delta >= 0 ? "下降 " : "上升 ") + format(Math.abs(delta)) + "°C），"
                    + (delta >= 0.5 ? "达到预期降温目标" : "降温不明显，可考虑延长通风时间");
        }
        if (actionType.contains("LIGHT") && decision.getBaselineLight() != null) {
            double before = decision.getBaselineLight().doubleValue();
            double delta = light - before;
            return "光照 " + Math.round(before) + " lux → " + Math.round(light) + " lux（"
                    + (delta >= 0 ? "+" : "") + Math.round(delta) + " lux），"
                    + (delta >= 50 ? "达到预期补光目标" : "补光效果不明显，请检查灯具功率");
        }
        return "已记录动作前后的环境数据";
    }

    private ActionRule chooseRule(double temperature, double humidity, double light, boolean occupancy) {
        if (occupancy && humidity < 40) {
            ActionRule rule = new ActionRule();
            rule.ruleCode = "HUMIDITY_LOW_HUMIDIFY";
            rule.triggerType = "HUMIDITY_LOW";
            rule.triggerValue = "humidity=" + format(humidity) + "%, threshold=40%";
            rule.actionType = "HUMIDIFIER_ON";
            rule.actionPayload = "{\"durationSeconds\":600,\"targetHumidity\":50}";
            rule.expectedEffect = "环境湿度预计提升 5%-10%，服务室更接近舒适区间";
            rule.explanation = "检测到有人且湿度低于 40%，启用加湿器 10 分钟";
            return rule;
        }
        if (occupancy && temperature > 28) {
            ActionRule rule = new ActionRule();
            rule.ruleCode = "TEMPERATURE_HIGH_FAN";
            rule.triggerType = "TEMPERATURE_HIGH";
            rule.triggerValue = "temperature=" + format(temperature) + "C, threshold=28C";
            rule.actionType = "FAN_ON";
            rule.actionPayload = "{\"durationSeconds\":300,\"targetTemperature\":26}";
            rule.expectedEffect = "环境温度预计下降 1-3°C，降低闷热感";
            rule.explanation = "检测到有人且温度高于 28°C，开启通风 5 分钟";
            return rule;
        }
        if (occupancy && light < 300) {
            ActionRule rule = new ActionRule();
            rule.ruleCode = "LIGHT_LOW_BRIGHTEN";
            rule.triggerType = "LIGHT_LOW";
            rule.triggerValue = "light=" + Math.round(light) + "lx, threshold=300lx";
            rule.actionType = "LIGHT_ON";
            rule.actionPayload = "{\"brightness\":70,\"targetLight\":400}";
            rule.expectedEffect = "服务区光照预计提升到 350-450 lux";
            rule.explanation = "检测到有人且光照低于 300 lux，开启补光";
            return rule;
        }
        return null;
    }

    private boolean inCooldown(String deviceId, String actionType) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from b_device_action where device_id=? and command_type=? " +
                        "and create_time > date_sub(now(), interval ? minute)",
                Integer.class, deviceId, actionType, actionCooldownMinutes);
        return count != null && count > 0;
    }

    private void attachActions(List<PhysicalDecision> decisions) {
        for (PhysicalDecision decision : decisions) {
            QueryWrapper<DeviceAction> wrapper = new QueryWrapper<>();
            wrapper.eq("decision_id", decision.getId()).orderByDesc("id").last("limit 1");
            decision.setLatestAction(actionMapper.selectOne(wrapper));
        }
    }

    private int count(String table, String condition) {
        String sql = "select count(*) from " + table + (condition == null ? "" : " where " + condition);
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class);
        return count == null ? 0 : count;
    }

    private Map<String, Object> context(double temperature, double humidity, double light, boolean occupancy) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("temperature", temperature);
        context.put("humidity", humidity);
        context.put("light", Math.round(light));
        context.put("occupancy", occupancy);
        return context;
    }

    private Map<String, Object> actionResult(DeviceAction action) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("accepted", true);
        result.put("actionId", action.getId());
        result.put("status", action.getStatus());
        result.put("deviceId", action.getDeviceId());
        return result;
    }

    private void validateEnvironment(double temperature, double humidity, double light) {
        if (!Double.isFinite(temperature) || !Double.isFinite(humidity) || !Double.isFinite(light)
                || temperature < -40 || temperature > 85
                || humidity < 0 || humidity > 100
                || light < 0 || light > 200000) {
            throw new IllegalArgumentException("环境数据超出允许范围");
        }
    }

    private String canonical(Object... parts) {
        StringBuilder builder = new StringBuilder();
        for (Object part : parts) {
            builder.append(part == null ? "" : String.valueOf(part)).append('|');
        }
        return builder.toString();
    }

    private String json(Map<String, Object> value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return String.valueOf(value);
        }
    }

    private String now() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
    }

    private String futureTime(int minutes) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss")
                .format(new Date(System.currentTimeMillis() + minutes * 60_000L));
    }

    private String format(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).toPlainString();
    }

    private String scale(BigDecimal value) {
        return value == null ? "0" : value.setScale(1, RoundingMode.HALF_UP).toPlainString();
    }

    private double doubleValue(Object value, double fallback) {
        try {
            return value == null ? fallback : Double.parseDouble(String.valueOf(value));
        } catch (Exception e) {
            return fallback;
        }
    }

    private boolean booleanValue(Object value, boolean fallback) {
        if (value == null) return fallback;
        if (value instanceof Boolean) return (Boolean) value;
        return "true".equalsIgnoreCase(String.valueOf(value)) || "1".equals(String.valueOf(value));
    }

    private String value(Map<String, Object> body, String key) {
        return body == null || body.get(key) == null ? null : String.valueOf(body.get(key));
    }

    private String defaultValue(String value, String fallback) {
        return StringUtils.hasText(value) ? value : fallback;
    }

    private String limit(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static final class ActionRule {
        String ruleCode;
        String triggerType;
        String triggerValue;
        String actionType;
        String actionPayload;
        String expectedEffect;
        String explanation;
    }
}
