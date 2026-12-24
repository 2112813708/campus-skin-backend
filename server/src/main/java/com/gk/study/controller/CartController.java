package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.User;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.service.CartService;
import com.gk.study.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/cart")
public class CartController {

    @Autowired
    private CartService cartService;

    @Autowired
    private UserService userService;

    @Access(level = AccessLevel.LOGIN)
    @GetMapping("/list")
    public APIResponse list(HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", cartService.list(parseLong(user.getId())));
    }

    @Access(level = AccessLevel.LOGIN)
    @PostMapping("/save")
    public APIResponse save(@RequestParam Long thingId,
                            @RequestParam(required = false) Long skuId,
                            @RequestParam(defaultValue = "1") Integer quantity,
                            HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        cartService.save(parseLong(user.getId()), thingId, skuId, quantity);
        return new APIResponse(ResponeCode.SUCCESS, "已加入购物车");
    }

    @Access(level = AccessLevel.LOGIN)
    @PostMapping("/update")
    public APIResponse update(@RequestParam Long id,
                              @RequestParam(required = false) Integer quantity,
                              @RequestParam(required = false) Integer checked,
                              HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        cartService.update(parseLong(user.getId()), id, quantity, checked);
        return new APIResponse(ResponeCode.SUCCESS, "更新成功");
    }

    @Access(level = AccessLevel.LOGIN)
    @PostMapping("/delete")
    public APIResponse delete(@RequestParam Long id, HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        cartService.delete(parseLong(user.getId()), id);
        return new APIResponse(ResponeCode.SUCCESS, "删除成功");
    }

    @Access(level = AccessLevel.LOGIN)
    @PostMapping("/clear")
    public APIResponse clear(HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        cartService.clear(parseLong(user.getId()));
        return new APIResponse(ResponeCode.SUCCESS, "清空成功");
    }

    /**
     * 支付成功后调用：把这次买到的商品从购物车里移除。
     */
    @Access(level = AccessLevel.LOGIN)
    @PostMapping("/removePurchased")
    public APIResponse removePurchased(@RequestParam String thingIds, HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        java.util.List<Long> ids = new java.util.ArrayList<>();
        for (String part : thingIds.split(",")) {
            Long id = parseLong(part.trim());
            if (id != null && id > 0) {
                ids.add(id);
            }
        }
        cartService.removePurchased(parseLong(user.getId()), ids);
        return new APIResponse(ResponeCode.SUCCESS, "已从购物车移除已购买商品");
    }

    private Long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (Exception e) {
            return null;
        }
    }
}
