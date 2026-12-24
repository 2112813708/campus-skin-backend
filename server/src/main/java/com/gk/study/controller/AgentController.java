package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.service.AgentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.util.Map;

@RestController
@RequestMapping("/agent")
public class AgentController {

    @Autowired
    private AgentService agentService;

    @PostMapping("/chat")
    public APIResponse chat(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        try {
            return new APIResponse(ResponeCode.SUCCESS, "回复成功",
                    agentService.chat(body,
                            request.getHeader("TOKEN"),
                            request.getHeader("ADMINTOKEN")));
        } catch (IllegalArgumentException e) {
            return new APIResponse(ResponeCode.FAIL, e.getMessage());
        }
    }

    @PostMapping("/confirm")
    public APIResponse confirm(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        try {
            String actionId = body == null || body.get("actionId") == null
                    ? null : String.valueOf(body.get("actionId"));
            return new APIResponse(ResponeCode.SUCCESS, "执行成功",
                    agentService.confirmAction(actionId,
                            request.getHeader("ADMINTOKEN"),
                            request.getHeader("TOKEN")));
        } catch (IllegalArgumentException e) {
            return new APIResponse(ResponeCode.FAIL, e.getMessage());
        }
    }

    @GetMapping("/health")
    public APIResponse health() {
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", agentService.health());
    }
}
