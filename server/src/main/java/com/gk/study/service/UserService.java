package com.gk.study.service;


import com.gk.study.entity.User;
import com.gk.study.permission.DataScope;

import java.util.List;

public interface UserService {
    List<User> getUserList(String keyword, DataScope dataScope, String operatorId);
    User getAdminUser(String username, String password);
    User getNormalUser(String username, String password);
    void createUser(User user);
    void deleteUser(String id);

    void updateUser(User user);

    void clearToken(String userId);

    User getUserByToken(String token);
    User getUserByUserName(String username);

    User getUserDetail(String userId);
}
