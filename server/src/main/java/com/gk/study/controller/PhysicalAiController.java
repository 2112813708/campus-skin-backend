package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.User;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.service.PhysicalAiService;
import com.gk.study.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.util.Map;

@RestController
@RequestMapping("/physical-ai")
public class PhysicalAiController {

    @Autowired
    private PhysicalAiService physicalAiService;

    @Autowired
    private UserService userService;

    @GetMapping("/overview")
    public APIResponse overview() {
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", physicalAiService.overview());
    }

    @GetMapping("/decisions")
    public APIResponse decisions(@RequestParam(defaultValue = "20") Integer limit) {
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", physicalAiService.decisions(limit));
    }

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/simulate")
    public APIResponse simulate(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        try {
            User admin = userService.getUserByToken(request.getHeader("ADMINTOKEN"));
            Long userId = admin == null ? null : parseLong(admin.getId());
            return new APIResponse(ResponeCode.SUCCESS, "模拟执行成功",
                    physicalAiService.simulate(body, userId));
        } catch (IllegalArgumentException e) {
            return new APIResponse(ResponeCode.FAIL, e.getMessage());
        }
    }

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/action")
    public APIResponse action(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        try {
            User admin = userService.getUserByToken(request.getHeader("ADMINTOKEN"));
            Long userId = admin == null ? null : parseLong(admin.getId());
            String commandType = body == null || body.get("commandType") == null
                    ? null : String.valueOf(body.get("commandType"));
            String reason = body == null || body.get("reason") == null
                    ? "管理员从虚拟空间提交设备动作" : String.valueOf(body.get("reason"));
            return new APIResponse(ResponeCode.SUCCESS, "动作已进入设备队列",
                    physicalAiService.createManualAction(commandType, reason, userId));
        } catch (IllegalArgumentException e) {
            return new APIResponse(ResponeCode.FAIL, e.getMessage());
        }
    }

    private Long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (Exception e) {
            return null;
        }
    }
}
