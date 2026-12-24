package com.gk.study.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.gk.study.service.StudioService;
import com.gk.study.entity.Studio;
import com.gk.study.mapper.StudioMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class StudioServiceImpl extends ServiceImpl<StudioMapper, Studio> implements StudioService {
    @Autowired
    StudioMapper mapper;

    @Override
    public List<Studio> getStudioList() {
        return mapper.selectList(new QueryWrapper<>());
    }

    @Override
    public void createStudio(Studio studio) {
        studio.setCreateTime(String.valueOf(System.currentTimeMillis()));
        mapper.insert(studio);
    }

    @Override
    public void deleteStudio(String id) {
        mapper.deleteById(id);
    }

    @Override
    public void updateStudio(Studio studio) {
        mapper.updateById(studio);
    }

    @Override
    public Studio getStudioById(String id) {
        return mapper.selectById(id);
    }
}