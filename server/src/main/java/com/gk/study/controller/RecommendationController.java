package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.User;
import com.gk.study.service.RecommendationService;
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
@RequestMapping("/recommendation")
public class RecommendationController {

    @Autowired
    private RecommendationService recommendationService;

    @Autowired
    private UserService userService;

    @GetMapping("/for-you")
    public APIResponse forYou(@RequestParam(defaultValue = "6") Integer limit,
                              @RequestParam(required = false) String anonymousId,
                              @RequestParam(defaultValue = "PORTAL") String scene,
                              @RequestParam(defaultValue = "true") boolean recordExposure,
                              HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        Long userId = user == null ? null : parseLong(user.getId());
        return new APIResponse(ResponeCode.SUCCESS, "查询成功",
                recommendationService.recommend(userId, anonymousId, scene, limit, recordExposure));
    }

    @PostMapping("/feedback")
    public APIResponse feedback(@RequestBody Map<String, Object> body) {
        recommendationService.feedback(
                string(body, "requestId"),
                longValue(body.get("thingId")),
                string(body, "eventType"),
                doubleValue(body.get("reward")));
        return new APIResponse(ResponeCode.SUCCESS, "反馈成功");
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

    private double doubleValue(Object value) {
        try {
            return value == null ? 0 : Double.parseDouble(String.valueOf(value));
        } catch (Exception e) {
            return 0;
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
