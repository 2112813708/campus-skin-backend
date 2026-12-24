package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.Device;
import com.gk.study.service.PhysicalAiService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.util.Map;

@RestController
@RequestMapping("/device")
public class DeviceController {

    @Autowired
    private PhysicalAiService physicalAiService;

    @Value("${device.bootstrap-secret}")
    private String configuredBootstrapSecret;

    @PostMapping("/register")
    public APIResponse register(@RequestBody Map<String, Object> body,
                                @RequestHeader(value = "X-Device-Bootstrap", required = false)
                                String bootstrapSecret) {
        try {
            if (bootstrapSecret == null || !bootstrapSecret.equals(configuredBootstrapSecret)) {
                return new APIResponse(ResponeCode.UNAUTHORIZED, "设备注册引导密钥错误");
            }
            return new APIResponse(ResponeCode.SUCCESS, "注册成功",
                    physicalAiService.register(body, bootstrapSecret));
        } catch (IllegalArgumentException e) {
            return new APIResponse(ResponeCode.FAIL, e.getMessage());
        }
    }

    @PostMapping("/heartbeat")
    public APIResponse heartbeat(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        try {
            Device device = physicalAiService.getDevice(string(body, "deviceId"));
            return new APIResponse(ResponeCode.SUCCESS, "心跳成功",
                    physicalAiService.heartbeat(
                            device,
                            longValue(body.get("timestamp")),
                            string(body, "nonce"),
                            string(body, "signature"),
                            string(body, "firmwareVersion"),
                            request.getRemoteAddr(),
                            string(body, "payload")));
        } catch (IllegalArgumentException e) {
            return new APIResponse(ResponeCode.FAIL, e.getMessage());
        }
    }

    @PostMapping("/environment/upload")
    public APIResponse uploadEnvironment(@RequestBody Map<String, Object> body) {
        try {
            Device device = physicalAiService.getDevice(string(body, "deviceId"));
            return new APIResponse(ResponeCode.SUCCESS, "数据接收成功",
                    physicalAiService.uploadEnvironment(
                            device,
                            longValue(body.get("timestamp")),
                            string(body, "nonce"),
                            string(body, "signature"),
                            doubleValue(body.get("temperature")),
                            doubleValue(body.get("humidity")),
                            doubleValue(body.get("light")),
                            booleanValue(body.get("occupancy")),
                            string(body, "payload")));
        } catch (IllegalArgumentException e) {
            return new APIResponse(ResponeCode.FAIL, e.getMessage());
        }
    }

    @PostMapping("/action/pending")
    public APIResponse pendingActions(@RequestBody Map<String, Object> body) {
        try {
            Device device = physicalAiService.getDevice(string(body, "deviceId"));
            return new APIResponse(ResponeCode.SUCCESS, "查询成功",
                    physicalAiService.pendingActions(
                            device,
                            longValue(body.get("timestamp")),
                            string(body, "nonce"),
                            string(body, "signature")));
        } catch (IllegalArgumentException e) {
            return new APIResponse(ResponeCode.FAIL, e.getMessage());
        }
    }

    @PostMapping("/action/ack")
    public APIResponse ackAction(@RequestBody Map<String, Object> body) {
        try {
            Device device = physicalAiService.getDevice(string(body, "deviceId"));
            return new APIResponse(ResponeCode.SUCCESS, "确认成功",
                    physicalAiService.ackAction(
                            device,
                            longValue(body.get("timestamp")),
                            string(body, "nonce"),
                            string(body, "signature"),
                            longValue(body.get("actionId")),
                            string(body, "status"),
                            string(body, "resultPayload")));
        } catch (IllegalArgumentException e) {
            return new APIResponse(ResponeCode.FAIL, e.getMessage());
        }
    }

    private String string(Map<String, Object> body, String key) {
        return body == null || body.get(key) == null ? null : String.valueOf(body.get(key));
    }

    private Long longValue(Object value) {
        if (value == null) return null;
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (Exception e) {
            return null;
        }
    }

    private double doubleValue(Object value) {
        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (Exception e) {
            return Double.NaN;
        }
    }

    private boolean booleanValue(Object value) {
        if (value == null) return false;
        if (value instanceof Boolean) return (Boolean) value;
        return "true".equalsIgnoreCase(String.valueOf(value)) || "1".equals(String.valueOf(value));
    }
}
