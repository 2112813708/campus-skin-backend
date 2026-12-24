package com.gk.study.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.gk.study.service.UserService;
import com.gk.study.entity.AccessToken;
import com.gk.study.entity.User;
import com.gk.study.mapper.AccessTokenMapper;
import com.gk.study.mapper.UserMapper;
import com.gk.study.mapper.OrderMapper;
import com.gk.study.entity.Order;
import com.gk.study.utils.MemberLevelUtils;
import com.gk.study.utils.TokenUtils;
import com.gk.study.permission.DataScope;
import com.gk.study.utils.DataScopeUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

    @Autowired
    UserMapper userMapper;

    @Autowired
    AccessTokenMapper accessTokenMapper;

    @Autowired
    OrderMapper orderMapper;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Override
    public List<User> getUserList(String keyword, DataScope dataScope, String operatorId) {
        QueryWrapper<User> queryWrapper = new QueryWrapper();
        if(StringUtils.isNotBlank(keyword)){
            // like查询
            queryWrapper.like("username", keyword);
        }
        if (dataScope == DataScope.TODAY) {
            queryWrapper.ge("create_time", DataScopeUtils.todayStartMillis());
        } else if (dataScope == DataScope.SELF) {
            queryWrapper.eq("id", operatorId == null ? "-1" : operatorId);
        }
        queryWrapper.orderBy(true, false, "create_time");
        List<User> list = userMapper.selectList(queryWrapper);
        for (User user : list) {
            fillMemberInfo(user);
        }
        return list;
    }

    private void fillMemberInfo(User user) {
        if (user == null || user.getId() == null) {
            return;
        }
        try {
            Long userId = Long.parseLong(user.getId());
            Integer score = jdbcTemplate.queryForObject(
                    "select coalesce(sum(amount), 0) from b_points_ledger where user_id = ?",
                    Integer.class, userId);
            int growth = user.getGrowthValue() == null ? 0 : user.getGrowthValue();
            if (user.getLevelExpireTime() != null) {
                try {
                    if (java.sql.Timestamp.valueOf(user.getLevelExpireTime()).toLocalDateTime()
                            .isBefore(java.time.LocalDateTime.now())) {
                        growth = 0;
                    }
                } catch (Exception ignored) {
                }
            }
            int level = MemberLevelUtils.levelCodeByPoints(growth);
            String[] names = {"普通会员", "白银会员", "黄金会员", "铂金会员", "钻石会员"};
            user.setMemberScore(score == null ? 0 : score);
            user.setMemberLevel(level);
            user.setMemberLevelName(names[level - 1]);
        } catch (Exception ignored) {
        }
    }

    private void recordLogin(User user) {
        if (user == null || user.getId() == null) {
            return;
        }
        try {
            Integer currentCount = jdbcTemplate.queryForObject(
                    "select coalesce(login_count,0) from b_user where id=?",
                    Integer.class, user.getId());
            jdbcTemplate.update(
                    "update b_user set login_count=coalesce(login_count,0)+1,last_login_time=now() where id=?",
                    user.getId());
            user.setLoginCount((currentCount == null ? 0 : currentCount) + 1);
            user.setLastLoginTime(java.time.LocalDateTime.now()
                    .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        } catch (Exception ignored) {
        }
    }

    @Override
    public User getAdminUser(String username, String password) {
        QueryWrapper<User> queryWrapper = new QueryWrapper();
        queryWrapper.eq("username", username);
        queryWrapper.eq("role", String.valueOf(User.AdminUser));
        queryWrapper.eq("status", "0");
        User user = userMapper.selectOne(queryWrapper);
        if (user != null && com.gk.study.utils.PasswordUtils.matches(password, user.getPassword())) {
            recordLogin(user);
            return user;
        }
        return null;
    }

    @Override
    public User getNormalUser(String username, String password) {
        QueryWrapper<User> queryWrapper = new QueryWrapper();
        queryWrapper.eq("username", username);
        queryWrapper.eq("role", String.valueOf(User.NormalUser));
        queryWrapper.eq("status", "0");
        User user = userMapper.selectOne(queryWrapper);
        if (user != null && com.gk.study.utils.PasswordUtils.matches(password, user.getPassword())) {
            recordLogin(user);
            fillMemberInfo(user);
            return user;
        }
        return null;
    }

    @Override
    public void createUser(User user) {
        userMapper.insert(user);
    }

    @Override
    public void deleteUser(String id) {
        userMapper.deleteById(id);
    }

    @Override
    public void updateUser(User user) {
        userMapper.updateById(user);
    }

    @Override
    public void clearToken(String userId) {
        UpdateWrapper<User> wrapper = new UpdateWrapper<>();
        wrapper.eq("id", userId).set("token", null);
        userMapper.update(null, wrapper);
    }

    @Override
    public User getUserByToken(String token) {
        if (token == null || token.trim().isEmpty()) {
            return null;
        }
        QueryWrapper<AccessToken> accessWrapper = new QueryWrapper<>();
        accessWrapper.eq("token_hash", TokenUtils.sha256(token));
        AccessToken accessToken = accessTokenMapper.selectOne(accessWrapper);
        if (accessToken != null) {
            if (accessToken.getRevoked() == null || accessToken.getRevoked() != 0
                    || accessToken.getExpireTime() == null
                    || accessToken.getExpireTime().isBefore(java.time.LocalDateTime.now())) {
                return null;
            }
            return userMapper.selectById(accessToken.getUserId());
        }
        // 兼容迁移前已存在的 b_user.token，用户重新登录后该旧 Token 会被清空
        QueryWrapper<User> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("token", token);
        return userMapper.selectOne(queryWrapper);
    }

    @Override
    public User getUserByUserName(String username) {
        QueryWrapper<User> queryWrapper = new QueryWrapper();
        queryWrapper.eq("username", username);
        return userMapper.selectOne(queryWrapper);
    }

    @Override
    public User getUserDetail(String userId) {
        QueryWrapper<User> queryWrapper = new QueryWrapper();
        queryWrapper.eq("id", userId);
        return userMapper.selectOne(queryWrapper);
    }
}
