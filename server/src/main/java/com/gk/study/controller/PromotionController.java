package com.gk.study.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.Promotion;
import com.gk.study.entity.Thing;
import com.gk.study.mapper.PromotionMapper;
import com.gk.study.mapper.ThingMapper;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/promotion")
public class PromotionController {

    @Autowired
    PromotionMapper promotionMapper;

    @Autowired
    ThingMapper thingMapper;

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/list", method = RequestMethod.GET)
    public APIResponse list() {
        QueryWrapper<Promotion> wrapper = new QueryWrapper<>();
        wrapper.orderByDesc("create_time");
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", promotionMapper.selectList(wrapper));
    }

    @RequestMapping(value = "/active", method = RequestMethod.GET)
    public APIResponse active(Long thingId) {
        Thing thing = thingId == null ? null : thingMapper.selectById(thingId);
        QueryWrapper<Promotion> wrapper = new QueryWrapper<>();
        String now = LocalDateTime.now().toString();
        wrapper.eq("status", 1).le("start_time", now).ge("end_time", now);
        wrapper.and(w -> {
            w.eq("scope_type", "ALL");
            if (thing != null) {
                w.or().eq("scope_type", "THING").eq("scope_id", thing.getId())
                        .or().eq("scope_type", "CATEGORY").eq("scope_id", thing.getClassificationId());
            }
        });
        wrapper.last("limit 1");
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", promotionMapper.selectOne(wrapper));
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/create", method = RequestMethod.POST)
    public APIResponse create(Promotion promotion) {
        String now = LocalDateTime.now().toString();
        promotion.setCreateTime(now);
        promotion.setUpdateTime(now);
        promotion.setStatus(promotion.getStatus() == null ? 1 : promotion.getStatus());
        promotionMapper.insert(promotion);
        return new APIResponse(ResponeCode.SUCCESS, "创建成功");
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/update", method = RequestMethod.POST)
    public APIResponse update(Promotion promotion) {
        promotion.setUpdateTime(LocalDateTime.now().toString());
        promotionMapper.updateById(promotion);
        return new APIResponse(ResponeCode.SUCCESS, "更新成功");
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/delete", method = RequestMethod.POST)
    public APIResponse delete(@RequestParam("ids") String ids) {
        if (ids == null || ids.trim().isEmpty()) {
            return new APIResponse(ResponeCode.FAIL, "请选择要删除的活动");
        }
        for (String id : ids.split(",")) {
            if (!id.trim().isEmpty()) {
                promotionMapper.deleteById(id.trim());
            }
        }
        return new APIResponse(ResponeCode.SUCCESS, "删除成功");
    }
}
