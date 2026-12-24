package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.service.WorldModelService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/world-model")
public class WorldModelController {

    @Autowired
    private WorldModelService worldModelService;

    @GetMapping("/predict")
    public APIResponse predict(@RequestParam(defaultValue = "stm32-01") String deviceId,
                               @RequestParam(required = false) String actionType,
                               @RequestParam(defaultValue = "30") int horizonMinutes) {
        try {
            return new APIResponse(ResponeCode.SUCCESS, "预测成功",
                    worldModelService.predict(deviceId, actionType, horizonMinutes));
        } catch (IllegalArgumentException e) {
            return new APIResponse(ResponeCode.FAIL, e.getMessage());
        }
    }
}
