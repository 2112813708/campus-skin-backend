package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.Technician;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.service.TechnicianService;
import com.gk.study.utils.FileUploadUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/technician")
public class TechnicianController {

    private final static Logger logger = LoggerFactory.getLogger(TechnicianController.class);

    @Autowired
    TechnicianService service;

    @Value("${File.uploadPath}")
    private String uploadPath;

    @RequestMapping(value = "/list", method = RequestMethod.GET)
    public APIResponse list(){
        List<Technician> list = service.getTechnicianList();
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", list);
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/create", method = RequestMethod.POST)
    @Transactional
    public APIResponse create(Technician technician) throws IOException {
        String image = saveAvatar(technician);
        if(StringUtils.hasText(image)) {
            technician.setAvatar(image);
        }
        service.createTechnician(technician);
        return new APIResponse(ResponeCode.SUCCESS, "创建成功");
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/delete", method = RequestMethod.POST)
    public APIResponse delete(String ids){
        String[] arr = ids.split(",");
        for (String id : arr) {
            service.deleteTechnician(id);
        }
        return new APIResponse(ResponeCode.SUCCESS, "删除成功");
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/update", method = RequestMethod.POST)
    @Transactional
    public APIResponse update(Technician technician) throws IOException {
        String image = saveAvatar(technician);
        if(StringUtils.hasText(image)) {
            technician.setAvatar(image);
        }
        service.updateTechnician(technician);
        return new APIResponse(ResponeCode.SUCCESS, "更新成功");
    }

    public String saveAvatar(Technician technician) throws IOException {
        String newFileName = FileUploadUtils.saveImage(technician.getAvatarFile(), uploadPath, "technician");
        if(StringUtils.hasText(newFileName)) {
            technician.setAvatar(newFileName);
        }
        return newFileName;
    }
}
