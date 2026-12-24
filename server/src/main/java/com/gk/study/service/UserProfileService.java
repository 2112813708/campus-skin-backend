package com.gk.study.service;

import com.gk.study.entity.UserProfileTag;

import java.util.List;
import java.util.Map;

public interface UserProfileService {
    Map<String, Object> rebuild(Long userId);

    Map<String, Object> getProfile(Long userId);

    List<UserProfileTag> listTags(Long userId);
}
