package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.User;
import com.gk.study.service.UserBehaviorService;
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
@RequestMapping("/behavior")
public class BehaviorController {

    @Autowired
    private UserBehaviorService userBehaviorService;

    @Autowired
    private UserService userService;

    @PostMapping("/track")
    public APIResponse track(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        Long userId = user == null ? null : parseLong(user.getId());
        userBehaviorService.record(
                userId,
                string(body, "anonymousId"),
                string(body, "eventType"),
                longValue(body.get("thingId")),
                string(body, "scene"),
                string(body, "source"),
                string(body, "metadata"));
        return new APIResponse(ResponeCode.SUCCESS, "记录成功");
    }

    @GetMapping("/recent")
    public APIResponse recent(@RequestParam(defaultValue = "50") Integer limit,
                              @RequestParam(required = false) String anonymousId,
                              HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        Long userId = user == null ? null : parseLong(user.getId());
        return new APIResponse(ResponeCode.SUCCESS, "查询成功",
                userBehaviorService.listRecent(userId, anonymousId, limit));
    }

    private String string(Map<String, Object> body, String key) {
        return body == null || body.get(key) == null ? null : String.valueOf(body.get(key));
    }

    private Long longValue(Object value) {
        try {
            return value == null ? null : Long.parseLong(String.valueOf(value));
        } catch (Exception e) {
            return null;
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
