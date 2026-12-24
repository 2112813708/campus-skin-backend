package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.service.VerificationCodeService;
import com.gk.study.utils.IpUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.util.Map;

@RestController
@RequestMapping("/verification")
public class VerificationController {

    @Autowired
    private VerificationCodeService verificationCodeService;

    @PostMapping("/send")
    public APIResponse send(@RequestParam String scene,
                            @RequestParam(defaultValue = "EMAIL") String channel,
                            @RequestParam String target,
                            HttpServletRequest request) {
        try {
            Map<String, Object> data = verificationCodeService.sendCode(
                    scene, channel, target, IpUtils.getIpAddr(request));
            return new APIResponse(ResponeCode.SUCCESS, "验证码已发送", data);
        } catch (IllegalArgumentException e) {
            return new APIResponse(ResponeCode.FAIL, e.getMessage());
        } catch (IllegalStateException e) {
            return new APIResponse(ResponeCode.FAIL, e.getMessage());
        }
    }
}
