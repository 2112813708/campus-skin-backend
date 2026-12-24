package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.User;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.service.UserProfileService;
import com.gk.study.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/profile")
public class UserProfileController {

    @Autowired
    private UserProfileService userProfileService;

    @Autowired
    private UserService userService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Access(level = AccessLevel.LOGIN)
    @GetMapping("/me")
    public APIResponse me(HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        if (user == null) {
            return new APIResponse(ResponeCode.UNAUTHORIZED, "未登录");
        }
        return new APIResponse(ResponeCode.SUCCESS, "查询成功",
                userProfileService.getProfile(parseLong(user.getId())));
    }

    @Access(level = AccessLevel.LOGIN)
    @PostMapping("/rebuild")
    public APIResponse rebuild(HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        if (user == null) {
            return new APIResponse(ResponeCode.UNAUTHORIZED, "未登录");
        }
        Long userId = parseLong(user.getId());
        userProfileService.rebuild(userId);
        return new APIResponse(ResponeCode.SUCCESS, "画像已更新",
                userProfileService.getProfile(userId));
    }

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/admin/detail")
    public APIResponse adminDetail(@RequestParam Long userId) {
        if (userId == null) {
            return new APIResponse(ResponeCode.FAIL, "用户不能为空");
        }
        List<Map<String, Object>> users = jdbcTemplate.queryForList(
                "select id,username,nickname,real_name,mobile,email,status,role,create_time," +
                        "growth_value,login_count,last_login_time from b_user where id=? limit 1",
                userId);
        if (users.isEmpty()) {
            return new APIResponse(ResponeCode.FAIL, "用户不存在");
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("user", users.get(0));
        result.put("profile", userProfileService.getProfile(userId));
        result.put("orderSummary", jdbcTemplate.queryForMap(
                "select count(*) order_count," +
                        "sum(case when status in ('2','3','4','5','6') then 1 else 0 end) paid_count," +
                        "coalesce(sum(case when status in ('2','3','4','5','6') " +
                        "then cast(price as decimal(12,2)) else 0 end),0) total_spend," +
                        "max(case when status in ('2','3','4','5','6') then order_time else null end) last_order_time " +
                        "from b_order where user_id=?",
                userId));
        result.put("behaviorSummary", jdbcTemplate.queryForMap(
                "select count(*) event_count," +
                        "sum(case when event_type='view' then 1 else 0 end) view_count," +
                        "sum(case when event_type='collect' then 1 else 0 end) collect_count," +
                        "sum(case when event_type='cart_add' then 1 else 0 end) cart_count," +
                        "sum(case when event_type='order_create' or event_type='pay' then 1 else 0 end) order_event_count," +
                        "max(event_time) last_active_time from b_user_behavior_event where user_id=?",
                userId));
        result.put("recentEvents", jdbcTemplate.queryForList(
                "select e.id,e.event_type,e.thing_id,e.scene,e.source,e.event_time," +
                        "t.title as thing_title from b_user_behavior_event e " +
                        "left join b_thing t on t.id=e.thing_id where e.user_id=? " +
                        "order by e.id desc limit 30",
                userId));
        result.put("recentOrders", jdbcTemplate.queryForList(
                "select o.id,o.order_number,o.price,o.count,o.status,o.order_time," +
                        "t.title as thing_title from b_order o left join b_thing t on t.id=o.thing_id " +
                        "where o.user_id=? order by o.id desc limit 20",
                userId));
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", result);
    }

    private Long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (Exception e) {
            return null;
        }
    }
}
