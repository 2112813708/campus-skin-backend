package com.gk.study.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.Notification;
import com.gk.study.entity.User;
import com.gk.study.mapper.NotificationMapper;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/notification")
public class NotificationController {

    @Autowired
    NotificationMapper notificationMapper;

    @Autowired
    UserService userService;

    @Access(level = AccessLevel.LOGIN)
    @RequestMapping(value = "/list", method = RequestMethod.GET)
    public APIResponse list(HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        if (user == null) {
            return new APIResponse(ResponeCode.UNAUTHORIZED, "未登录");
        }
        QueryWrapper<Notification> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", user.getId()).orderByDesc("create_time").last("limit 100");
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", notificationMapper.selectList(wrapper));
    }

    @Access(level = AccessLevel.LOGIN)
    @RequestMapping(value = "/readAll", method = RequestMethod.POST)
    public APIResponse readAll(HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        if (user == null) {
            return new APIResponse(ResponeCode.UNAUTHORIZED, "未登录");
        }
        UpdateWrapper<Notification> wrapper = new UpdateWrapper<>();
        wrapper.eq("user_id", user.getId()).set("is_read", 1);
        notificationMapper.update(null, wrapper);
        return new APIResponse(ResponeCode.SUCCESS, "已读");
    }
}
