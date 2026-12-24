package com.gk.study.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.gk.study.entity.EnvironmentData;
import com.gk.study.mapper.EnvironmentMapper;
import com.gk.study.service.EnvironmentService;
import org.springframework.stereotype.Service;

@Service
public class EnvironmentServiceImpl extends ServiceImpl<EnvironmentMapper, EnvironmentData> implements EnvironmentService {
}
