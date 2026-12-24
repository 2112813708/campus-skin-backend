package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.User;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.service.LegalService;
import com.gk.study.service.UserService;
import com.gk.study.utils.IpUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/legal")
public class LegalController {

    @Autowired
    private LegalService legalService;

    @Autowired
    private UserService userService;

    @GetMapping("/current")
    public APIResponse current() {
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", legalService.currentDocuments());
    }

    @Access(level = AccessLevel.LOGIN)
    @PostMapping("/accept")
    public APIResponse accept(@RequestParam(defaultValue = "ALL") String type,
                              @RequestParam(required = false) String version,
                              HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        if (user == null) {
            return new APIResponse(ResponeCode.UNAUTHORIZED, "未登录");
        }
        if ("ALL".equalsIgnoreCase(type)) {
            legalService.recordConsent(Long.parseLong(user.getId()), "PRIVACY",
                    version, IpUtils.getIpAddr(request), request.getHeader("User-Agent"));
            legalService.recordConsent(Long.parseLong(user.getId()), "USER_AGREEMENT",
                    version, IpUtils.getIpAddr(request), request.getHeader("User-Agent"));
        } else {
            legalService.recordConsent(Long.parseLong(user.getId()), type,
                    version, IpUtils.getIpAddr(request), request.getHeader("User-Agent"));
        }
        return new APIResponse(ResponeCode.SUCCESS, "协议确认成功");
    }
}
