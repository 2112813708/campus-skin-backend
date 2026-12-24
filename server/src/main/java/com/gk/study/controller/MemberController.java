package com.gk.study.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.Order;
import com.gk.study.entity.User;
import com.gk.study.entity.UserCoupon;
import com.gk.study.mapper.OrderMapper;
import com.gk.study.mapper.UserCouponMapper;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.service.UserService;
import com.gk.study.service.CacheService;
import com.gk.study.utils.MemberLevelUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 会员中心：会员等级、消费累计、积分签到。
 */
@RestController
@RequestMapping("/member")
public class MemberController {

    private static final int[] LEVEL_THRESHOLDS = {500, 2000, 5000, 10000};
    private static final String[] LEVEL_NAMES = {"普通会员", "白银会员", "黄金会员", "铂金会员", "钻石会员"};
    private static final double[] LEVEL_DISCOUNTS = {1.00, 0.98, 0.95, 0.92, 0.90};

    @Autowired
    private UserService userService;

    @Autowired
    private OrderMapper orderMapper;

    @Autowired
    private UserCouponMapper userCouponMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CacheService cacheService;

    @Access(level = AccessLevel.LOGIN)
    @GetMapping("/info")
    public APIResponse info(HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        if (user == null) {
            return new APIResponse(ResponeCode.FAIL, "未登录");
        }
        Long userId = Long.parseLong(user.getId());
        String cacheKey = "member:info:" + userId;
        Map<String, Object> cached = cacheService.get(cacheKey, Map.class);
        if (cached != null) {
            return new APIResponse(ResponeCode.SUCCESS, "查询成功", cached);
        }

        QueryWrapper<Order> orderWrapper = new QueryWrapper<>();
        orderWrapper.eq("user_id", userId).eq("status", "2");
        List<Order> paidOrders = orderMapper.selectList(orderWrapper);

        double totalAmount = 0;
        for (Order order : paidOrders) {
            totalAmount += parseAmount(order.getPrice());
        }

        int storedScore = parseScore(user.getScore());
        int spendScore = pointsSum(userId, "ORDER");
        int bonusScore = pointsSum(userId, "CHECKIN");
        int checkinCount = checkinCount(userId);
        int score = pointsBalance(userId);
        // 会员积分以流水账本为准，并把用户表缓存字段同步修正
        if (storedScore != score) {
            User updateUser = new User();
            updateUser.setId(user.getId());
            updateUser.setScore(String.valueOf(score));
            userService.updateUser(updateUser);
        }
        int growthValue = user.getGrowthValue() == null ? 0 : user.getGrowthValue();
        boolean levelExpired = false;
        if (user.getLevelExpireTime() != null) {
            try {
                levelExpired = java.sql.Timestamp.valueOf(user.getLevelExpireTime()).toLocalDateTime()
                        .isBefore(LocalDateTime.now());
            } catch (Exception ignored) {
            }
        }
        int effectiveGrowth = levelExpired ? 0 : growthValue;
        int levelCode = MemberLevelUtils.levelCodeByPoints(effectiveGrowth);

        QueryWrapper<UserCoupon> couponWrapper = new QueryWrapper<>();
        couponWrapper.eq("user_id", userId).eq("status", 1);
        long couponCount = userCouponMapper.selectCount(couponWrapper);

        Map<String, Object> map = new HashMap<>();
        map.put("userId", user.getId());
        map.put("username", user.getUsername());
        map.put("nickname", user.getNickname());
        map.put("avatar", user.getAvatar());
        map.put("totalAmount", Math.round(totalAmount * 100) / 100.0);
        map.put("orderCount", paidOrders.size());
        map.put("score", score);
        map.put("growthValue", growthValue);
        map.put("levelExpireTime", user.getLevelExpireTime());
        map.put("spendScore", spendScore);
        map.put("bonusScore", bonusScore);
        map.put("checkinCount", checkinCount);
        map.put("couponCount", couponCount);
        map.put("levelCode", levelCode);
        map.put("levelName", LEVEL_NAMES[levelCode - 1]);
        map.put("discount", LEVEL_DISCOUNTS[levelCode - 1]);
        map.put("todayChecked", isCheckedIn(userId));
        map.put("pointsList", jdbcTemplate.queryForList(
                "select id, amount, source, source_id as sourceId, remark, expire_time as expireTime, create_time as createTime " +
                        "from b_points_ledger where user_id = ? order by create_time desc, id desc limit 20",
                userId));

        if (levelCode < LEVEL_NAMES.length) {
            map.put("nextLevelName", LEVEL_NAMES[levelCode]);
            map.put("nextThreshold", LEVEL_THRESHOLDS[levelCode - 1]);
            double progress = Math.min(100, effectiveGrowth * 1.0 / LEVEL_THRESHOLDS[levelCode - 1] * 100);
            map.put("progress", Math.round(progress * 10) / 10.0);
        } else {
            map.put("nextLevelName", "已达最高等级");
            map.put("nextThreshold", 0);
            map.put("progress", 100);
        }
        cacheService.put(cacheKey, map, 1);
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", map);
    }

    @Access(level = AccessLevel.LOGIN)
    @PostMapping("/checkin")
    public APIResponse checkin(HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        if (user == null) {
            return new APIResponse(ResponeCode.FAIL, "未登录");
        }
        Long userId = Long.parseLong(user.getId());
        if (isCheckedIn(userId)) {
            return new APIResponse(ResponeCode.FAIL, "今日已签到，明天再来");
        }

        String today = new SimpleDateFormat("yyyy-MM-dd").format(new Date());
        jdbcTemplate.update(
                "insert into b_member_checkin (user_id, checkin_date, create_time) values (?, ?, ?)",
                userId, today, new java.sql.Timestamp(System.currentTimeMillis()));

        jdbcTemplate.update(
                "insert ignore into b_points_ledger " +
                        "(user_id, amount, source, source_id, remark, expire_time, create_time) " +
                        "values (?, 5, 'CHECKIN', ?, '每日签到奖励', date_add(now(), interval 365 day), now())",
                userId, today);
        int newScore = pointsBalance(userId);
        // 签到和消费一样要累计成长值，否则会员等级进度永远不会变化
        jdbcTemplate.update(
                "update b_user set growth_value = coalesce(growth_value, 0) + 5, " +
                        "level_expire_time = date_add(now(), interval 1 year) where id = ?",
                userId);
        User updateUser = new User();
        updateUser.setId(user.getId());
        updateUser.setScore(String.valueOf(newScore));
        userService.updateUser(updateUser);
        cacheService.evict("member:info:" + userId);

        User refreshed = userService.getUserDetail(user.getId());
        Map<String, Object> map = new HashMap<>();
        map.put("score", newScore);
        map.put("reward", 5);
        map.put("growthValue", refreshed == null || refreshed.getGrowthValue() == null
                ? 5 : refreshed.getGrowthValue());
        map.put("checkinCount", checkinCount(userId));
        return new APIResponse(ResponeCode.SUCCESS, "签到成功，积分+5", map);
    }

    private boolean isCheckedIn(Long userId) {
        String today = new SimpleDateFormat("yyyy-MM-dd").format(new Date());
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from b_member_checkin where user_id = ? and checkin_date = ?",
                Integer.class, userId, today);
        return count != null && count > 0;
    }

    private int checkinCount(Long userId) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from b_member_checkin where user_id = ?",
                Integer.class, userId);
        return count == null ? 0 : count;
    }

    private double parseAmount(String value) {
        if (value == null || value.trim().isEmpty()) {
            return 0;
        }
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private double totalAmount(Long userId) {
        QueryWrapper<Order> orderWrapper = new QueryWrapper<>();
        orderWrapper.eq("user_id", userId).eq("status", "2");
        List<Order> paidOrders = orderMapper.selectList(orderWrapper);
        double total = 0;
        for (Order order : paidOrders) {
            total += parseAmount(order.getPrice());
        }
        return total;
    }

    private int parseScore(String value) {
        if (value == null || value.trim().isEmpty()) {
            return 0;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private int pointsBalance(Long userId) {
        Integer balance = jdbcTemplate.queryForObject(
                "select coalesce(sum(amount), 0) from b_points_ledger " +
                        "where user_id = ? and (amount < 0 or expire_time is null or expire_time > now())",
                Integer.class, userId);
        return balance == null ? 0 : balance;
    }

    private int pointsSum(Long userId, String source) {
        Integer points = jdbcTemplate.queryForObject(
                "select coalesce(sum(amount), 0) from b_points_ledger where user_id = ? and source = ?",
                Integer.class, userId, source);
        return points == null ? 0 : points;
    }
}
