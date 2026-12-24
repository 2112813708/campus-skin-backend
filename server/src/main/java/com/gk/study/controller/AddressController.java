package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.Address;
import com.gk.study.entity.User;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.service.AddressService;
import com.gk.study.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/address")
public class AddressController {

    private final static Logger logger = LoggerFactory.getLogger(AddressController.class);

    @Autowired
    AddressService service;

    @Autowired
    UserService userService;

    @Access(level = AccessLevel.LOGIN)
    @RequestMapping(value = "/list", method = RequestMethod.GET)
    public APIResponse list(String userId, HttpServletRequest request){
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        if(user == null) {
            return new APIResponse(ResponeCode.FAIL, "未登录");
        }
        if(!user.getRole().equals(String.valueOf(User.AdminUser))) {
            userId = user.getId();
        }
        List<Address> list =  service.getAddressList(userId);
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", list);
    }

    @Access(level = AccessLevel.LOGIN)
    @RequestMapping(value = "/create", method = RequestMethod.POST)
    @Transactional
    public APIResponse create(Address address, HttpServletRequest request) throws IOException {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        if(user == null) {
            return new APIResponse(ResponeCode.FAIL, "未登录");
        }
        address.setUserId(user.getId());
        if("1".equals(address.getDef())){
            List<Address> list =  service.getAddressList(user.getId());
            for(Address address1: list) {
                address1.setDef("0");
                service.updateAddress(address1);
            }
        }
        service.createAddress(address);
        return new APIResponse(ResponeCode.SUCCESS, "创建成功");
    }

    @Access(level = AccessLevel.LOGIN)
    @RequestMapping(value = "/delete", method = RequestMethod.POST)
    public APIResponse delete(String ids, HttpServletRequest request){
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        if(user == null) {
            return new APIResponse(ResponeCode.FAIL, "未登录");
        }
        String[] arr = ids.split(",");
        for (String id : arr) {
            Address address = service.getAddressById(id);
            if(address == null || !user.getId().equals(address.getUserId())) {
                return new APIResponse(ResponeCode.FAIL, "非法操作");
            }
        }
        for (String id : arr) {
            service.deleteAddress(id);
        }
        return new APIResponse(ResponeCode.SUCCESS, "删除成功");
    }

    @Access(level = AccessLevel.LOGIN)
    @RequestMapping(value = "/update", method = RequestMethod.POST)
    @Transactional
    public APIResponse update(Address address, HttpServletRequest request) throws IOException {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        if(user == null || address.getId() == null) {
            return new APIResponse(ResponeCode.FAIL, "非法操作");
        }
        Address dbAddress = service.getAddressById(String.valueOf(address.getId()));
        if(dbAddress == null || !user.getId().equals(dbAddress.getUserId())) {
            return new APIResponse(ResponeCode.FAIL, "非法操作");
        }
        address.setUserId(user.getId());
        if("1".equals(address.getDef())){
            List<Address> list =  service.getAddressList(user.getId());
            for(Address address1: list) {
                address1.setDef("0");
                service.updateAddress(address1);
            }
        }
        service.updateAddress(address);
        return new APIResponse(ResponeCode.SUCCESS, "更新成功");
    }

}
