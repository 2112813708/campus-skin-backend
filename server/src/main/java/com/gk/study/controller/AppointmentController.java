package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.Appointment;
import com.gk.study.entity.User;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.service.AppointmentService;
import com.gk.study.service.UserBehaviorService;
import com.gk.study.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.util.List;

@RestController
@RequestMapping("/appointment")
public class AppointmentController {

    private final static Logger logger = LoggerFactory.getLogger(AppointmentController.class);

    @Autowired
    AppointmentService service;

    @Autowired
    UserService userService;

    @Autowired
    UserBehaviorService userBehaviorService;

    @RequestMapping(value = "/list", method = RequestMethod.GET)
    public APIResponse list(String userId, HttpServletRequest request){
        String token = request.getHeader("TOKEN");
        String adminToken = request.getHeader("ADMINTOKEN");
        User user = null;
        boolean isAdmin = false;
        
        if(adminToken != null && !adminToken.isEmpty()) {
            user = userService.getUserByToken(adminToken);
            if(user != null && user.getRole().equals(String.valueOf(User.AdminUser))) {
                isAdmin = true;
            }
        }
        if(!isAdmin) {
            if(token == null || token.isEmpty()) {
                return new APIResponse(ResponeCode.UNAUTHORIZED, "未登录");
            }
            user = userService.getUserByToken(token);
            if(user == null) {
                return new APIResponse(ResponeCode.UNAUTHORIZED, "未登录");
            }
            // 普通用户只能查看自己的预约，忽略传入的 userId
            userId = user.getId();
        }
        
        List<Appointment> list = service.getAppointmentList(isAdmin ? null : userId);
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", list);
    }

    @Access(level = AccessLevel.LOGIN)
    @RequestMapping(value = "/create", method = RequestMethod.POST)
    @Transactional
    public APIResponse create(Appointment appointment, HttpServletRequest request) {
        String token = request.getHeader("TOKEN");
        User user = userService.getUserByToken(token);
        if (user == null) {
            return new APIResponse(ResponeCode.FAIL, "未登录");
        }
        if (appointment.getTechnicianId() == null || appointment.getStudioId() == null
                || appointment.getAppointmentDate() == null || appointment.getAppointmentTime() == null
                || appointment.getAppointmentDate().trim().isEmpty()
                || appointment.getAppointmentTime().trim().isEmpty()) {
            return new APIResponse(ResponeCode.FAIL, "请选择技师、工作室和预约时间");
        }
        appointment.setUserId(user.getId());
        service.createAppointment(appointment);
        userBehaviorService.record(parseLong(user.getId()), null, "appointment_create",
                null, "APPOINTMENT", "WEB", "technicianId=" + appointment.getTechnicianId());
        return new APIResponse(ResponeCode.SUCCESS, "预约成功");
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/delete", method = RequestMethod.POST)
    public APIResponse delete(String ids){
        String[] arr = ids.split(",");
        for (String id : arr) {
            service.deleteAppointment(id);
        }
        return new APIResponse(ResponeCode.SUCCESS, "删除成功");
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/update", method = RequestMethod.POST)
    @Transactional
    public APIResponse update(Appointment appointment) {
        service.updateAppointment(appointment);
        return new APIResponse(ResponeCode.SUCCESS, "更新成功");
    }

    @Access(level = AccessLevel.LOGIN)
    @RequestMapping(value = "/cancel", method = RequestMethod.POST)
    @Transactional
    public APIResponse cancel(String id, HttpServletRequest request) {
        String token = request.getHeader("TOKEN");
        User user = userService.getUserByToken(token);
        Appointment appointment = service.getAppointmentById(id);
        if (user == null || appointment == null || !user.getId().equals(appointment.getUserId())) {
            return new APIResponse(ResponeCode.FAIL, "非法操作");
        }
        service.cancelAppointment(id);
        return new APIResponse(ResponeCode.SUCCESS, "取消成功");
    }

    private Long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (Exception e) {
            return null;
        }
    }
}
