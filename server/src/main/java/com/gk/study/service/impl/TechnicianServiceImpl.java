package com.gk.study.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.gk.study.service.TechnicianService;
import com.gk.study.entity.Technician;
import com.gk.study.mapper.TechnicianMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class TechnicianServiceImpl extends ServiceImpl<TechnicianMapper, Technician> implements TechnicianService {
    @Autowired
    TechnicianMapper mapper;

    @Override
    public List<Technician> getTechnicianList() {
        return mapper.selectList(new QueryWrapper<>());
    }

    @Override
    public void createTechnician(Technician technician) {
        technician.setCreateTime(String.valueOf(System.currentTimeMillis()));
        mapper.insert(technician);
    }

    @Override
    public void deleteTechnician(String id) {
        mapper.deleteById(id);
    }

    @Override
    public void updateTechnician(Technician technician) {
        mapper.updateById(technician);
    }

    @Override
    public Technician getTechnicianById(String id) {
        return mapper.selectById(id);
    }
}