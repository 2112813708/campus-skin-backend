package com.gk.study.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.EnvironmentData;
import com.gk.study.service.EnvironmentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 环境数据接收与查询接口。
 * STM32 + ESP8266 通过 HTTP POST 上报温湿度、光照数据。
 */
@RestController
@RequestMapping("/env")
public class EnvironmentController {

    private static final Logger log = LoggerFactory.getLogger(EnvironmentController.class);

    @Autowired
    private EnvironmentService environmentService;

    @PostMapping("/upload")
    public APIResponse uploadEnvData(@RequestBody Map<String, Object> data) {
        Double temperature = parseDouble(data.get("temperature"));
        Double humidity = parseDouble(data.get("humidity"));
        Double light = parseDouble(data.get("light"));
        if (temperature == null || humidity == null || light == null
                || temperature < -40 || temperature > 85
                || humidity < 0 || humidity > 100
                || light < 0 || light > 200000) {
            return new APIResponse(ResponeCode.FAIL, "环境数据非法");
        }

        EnvironmentData env = new EnvironmentData();
        env.setDeviceId(data.get("deviceId") == null ? "stm32-01" : String.valueOf(data.get("deviceId")));
        env.setTemperature(String.format("%.1f", temperature));
        env.setHumidity(String.format("%.1f", humidity));
        env.setLight(String.valueOf(Math.round(light)));
        env.setCreateTime(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
        environmentService.save(env);
        return new APIResponse(ResponeCode.SUCCESS, "数据接收成功");
    }

    @GetMapping("/latest")
    public APIResponse latest() {
        QueryWrapper<EnvironmentData> wrapper = new QueryWrapper<>();
        wrapper.orderByDesc("id").last("LIMIT 1");
        EnvironmentData latest = environmentService.getOne(wrapper);
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", latest);
    }

    @GetMapping("/list")
    public APIResponse list(Integer limit) {
        int size = limit == null ? 50 : Math.max(1, Math.min(200, limit));
        QueryWrapper<EnvironmentData> wrapper = new QueryWrapper<>();
        wrapper.orderByDesc("id").last("LIMIT " + size);
        List<EnvironmentData> list = environmentService.list(wrapper);
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", list);
    }

    private Double parseDouble(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return Double.parseDouble(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
