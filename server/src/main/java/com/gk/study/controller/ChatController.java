package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.service.AgentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.util.Map;

/**
 * Backward-compatible customer-service endpoint.
 * All messages are routed through the unified tool agent instead of keyword replies.
 */
@RestController
@RequestMapping("/chat")
public class ChatController {

    @Autowired
    private AgentService agentService;

    @PostMapping("/reply")
    public APIResponse reply(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        try {
            Map<String, Object> result = agentService.chat(
                    body,
                    request.getHeader("TOKEN"),
                    request.getHeader("ADMINTOKEN"));
            return new APIResponse(ResponeCode.SUCCESS, "回复成功", result);
        } catch (IllegalArgumentException e) {
            return new APIResponse(ResponeCode.FAIL, e.getMessage());
        }
    }
}
