package com.gk.study.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.Appointment;
import com.gk.study.entity.Studio;
import com.gk.study.mapper.AppointmentMapper;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.service.StudioService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

@RestController
@RequestMapping("/studio")
public class StudioController {

    private final static Logger logger = LoggerFactory.getLogger(StudioController.class);

    @Autowired
    StudioService service;

    @Autowired
    AppointmentMapper appointmentMapper;

    @RequestMapping(value = "/list", method = RequestMethod.GET)
    public APIResponse list(String date, String time){
        List<Studio> list = service.getStudioList();
        if (StringUtils.hasText(date) && StringUtils.hasText(time)) {
            for (Studio studio : list) {
                QueryWrapper<Appointment> wrapper = new QueryWrapper<>();
                wrapper.eq("studio_id", studio.getId());
                wrapper.eq("appointment_date", date);
                wrapper.eq("appointment_time", time);
                wrapper.in("status", Arrays.asList("0", "1"));
                studio.setStatus(appointmentMapper.selectCount(wrapper) > 0 ? "0" : "1");
            }
        }
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", list);
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/create", method = RequestMethod.POST)
    @Transactional
    public APIResponse create(Studio studio) {
        service.createStudio(studio);
        return new APIResponse(ResponeCode.SUCCESS, "创建成功");
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/delete", method = RequestMethod.POST)
    public APIResponse delete(String ids){
        String[] arr = ids.split(",");
        for (String id : arr) {
            service.deleteStudio(id);
        }
        return new APIResponse(ResponeCode.SUCCESS, "删除成功");
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/update", method = RequestMethod.POST)
    @Transactional
    public APIResponse update(Studio studio) {
        service.updateStudio(studio);
        return new APIResponse(ResponeCode.SUCCESS, "更新成功");
    }
}
