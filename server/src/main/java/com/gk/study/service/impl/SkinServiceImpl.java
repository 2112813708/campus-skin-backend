package com.gk.study.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.gk.study.entity.SkinReport;
import com.gk.study.mapper.SkinReportMapper;
import com.gk.study.service.SkinService;
import org.springframework.stereotype.Service;

@Service
public class SkinServiceImpl extends ServiceImpl<SkinReportMapper, SkinReport> implements SkinService {
}
