package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.service.EnvStateV2Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/world-model/v2")
public class EnvStateV2Controller {

    @Autowired
    private EnvStateV2Service service;

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/train")
    public APIResponse train() {
        try {
            return new APIResponse(ResponeCode.SUCCESS, "训练完成", service.train());
        } catch (IllegalArgumentException e) {
            return new APIResponse(ResponeCode.FAIL, e.getMessage());
        }
    }

    @GetMapping("/status")
    public APIResponse status() {
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", service.status());
    }

    @GetMapping("/predict")
    public APIResponse predict(@RequestParam(defaultValue = "stm32-01") String deviceId,
                               @RequestParam(required = false) String actionType,
                               @RequestParam(required = false) Boolean occupancy) {
        try {
            return new APIResponse(ResponeCode.SUCCESS, "预测成功",
                    service.predict(deviceId, actionType, occupancy));
        } catch (IllegalArgumentException e) {
            return new APIResponse(ResponeCode.FAIL, e.getMessage());
        }
    }

    @GetMapping("/plan")
    public APIResponse plan(@RequestParam(defaultValue = "stm32-01") String deviceId,
                            @RequestParam(required = false) Boolean occupancy) {
        try {
            return new APIResponse(ResponeCode.SUCCESS, "规划成功",
                    service.plan(deviceId, occupancy));
        } catch (IllegalArgumentException e) {
            return new APIResponse(ResponeCode.FAIL, e.getMessage());
        }
    }
}
