package com.gk.study.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.gk.study.entity.Thing;
import com.gk.study.entity.ThingTag;
import com.gk.study.entity.ThingSku;
import com.gk.study.entity.ThingImage;
import com.gk.study.entity.Classification;
import com.gk.study.mapper.ThingMapper;
import com.gk.study.mapper.ThingTagMapper;
import com.gk.study.mapper.ThingSkuMapper;
import com.gk.study.mapper.ThingImageMapper;
import com.gk.study.mapper.ClassificationMapper;
import com.gk.study.service.ThingService;
import com.gk.study.service.CacheService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ThingServiceImpl extends ServiceImpl<ThingMapper, Thing> implements ThingService {
    @Autowired
    ThingMapper mapper;

    @Autowired
    ThingTagMapper thingTagMapper;

    @Autowired
    ClassificationMapper classificationMapper;

    @Autowired
    ThingSkuMapper thingSkuMapper;

    @Autowired
    ThingImageMapper thingImageMapper;

    @Autowired
    CacheService cacheService;

    @Override
    public List<Thing> getThingList(String keyword, String sort, String c, String tag) {
        QueryWrapper<Thing> queryWrapper = new QueryWrapper<>();

        // 搜索
        queryWrapper.like(StringUtils.isNotBlank(keyword), "title", keyword);

        // 排序
        if (StringUtils.isNotBlank(sort)) {
            if (sort.equals("recent")) {
                queryWrapper.orderBy(true, false, "create_time");
            } else if (sort.equals("hot") || sort.equals("recommend")) {
                queryWrapper.orderBy(true, false, "pv");
            }
        }else {
            queryWrapper.orderBy(true, false, "create_time");
        }

        // 根据分类筛选
        if (StringUtils.isNotBlank(c) && !c.equals("-1")) {
            List<Long> categoryIds = collectCategoryIds(Long.parseLong(c));
            queryWrapper.in("classification_id", categoryIds);
        }

        List<Thing> things = mapper.selectList(queryWrapper);

        // tag筛选
        if (StringUtils.isNotBlank(tag)) {
            List<Thing> tThings = new ArrayList<>();
            QueryWrapper<ThingTag> thingTagQueryWrapper = new QueryWrapper<>();
            thingTagQueryWrapper.eq("tag_id", tag);
            List<ThingTag> thingTagList = thingTagMapper.selectList(thingTagQueryWrapper);
            for (Thing thing : things) {
                for (ThingTag thingTag : thingTagList) {
                    if (thing.getId().equals(thingTag.getThingId())) {
                        tThings.add(thing);
                    }
                }
            }
            things.clear();
            things.addAll(tThings);
        }

        // 附加tag
        for (Thing thing : things) {
            QueryWrapper<ThingTag> thingTagQueryWrapper = new QueryWrapper<>();
            thingTagQueryWrapper.lambda().eq(ThingTag::getThingId, thing.getId());
            List<ThingTag> thingTags = thingTagMapper.selectList(thingTagQueryWrapper);
            List<Long> tags = thingTags.stream().map(ThingTag::getTagId).collect(Collectors.toList());
            thing.setTags(tags);
        }
        return things;
    }

    @Override
    public Map<String, Object> searchThings(String keyword, String sort, String c, String tag,
                                            int page, int pageSize) {
        QueryWrapper<Thing> queryWrapper = buildSearchWrapper(keyword, sort, c, tag);
        Page<Thing> pageResult = mapper.selectPage(new Page<>(page, pageSize), queryWrapper);
        List<Thing> things = pageResult.getRecords();
        attachTags(things);

        Map<String, Object> result = new HashMap<>();
        result.put("list", things);
        result.put("total", pageResult.getTotal());
        result.put("page", pageResult.getCurrent());
        result.put("pageSize", pageResult.getSize());
        return result;
    }

    @Override
    public List<String> suggestTitles(String keyword, int limit) {
        if (StringUtils.isBlank(keyword)) {
            return new ArrayList<>();
        }
        QueryWrapper<Thing> wrapper = new QueryWrapper<>();
        wrapper.select("distinct title")
                .like("title", keyword.trim())
                .eq("status", "0")
                .orderByDesc("pv")
                .last("limit " + limit);
        return mapper.selectList(wrapper).stream()
                .map(Thing::getTitle)
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.toList());
    }

    private QueryWrapper<Thing> buildSearchWrapper(String keyword, String sort, String c, String tag) {
        QueryWrapper<Thing> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("status", "0");
        queryWrapper.like(StringUtils.isNotBlank(keyword), "title", keyword == null ? null : keyword.trim());

        if (StringUtils.isNotBlank(c) && !"-1".equals(c)) {
            queryWrapper.in("classification_id", collectCategoryIds(Long.parseLong(c)));
        }

        if (StringUtils.isNotBlank(tag)) {
            QueryWrapper<ThingTag> thingTagQueryWrapper = new QueryWrapper<>();
            thingTagQueryWrapper.eq("tag_id", tag);
            List<Long> thingIds = thingTagMapper.selectList(thingTagQueryWrapper).stream()
                    .map(ThingTag::getThingId)
                    .distinct()
                    .collect(Collectors.toList());
            if (thingIds.isEmpty()) {
                queryWrapper.eq("id", -1);
            } else {
                queryWrapper.in("id", thingIds);
            }
        }

        if ("price_asc".equals(sort)) {
            queryWrapper.orderByAsc("CAST(price AS DECIMAL(10,2))");
        } else if ("price_desc".equals(sort)) {
            queryWrapper.orderByDesc("CAST(price AS DECIMAL(10,2))");
        } else if ("hot".equals(sort) || "recommend".equals(sort)) {
            queryWrapper.orderByDesc("pv");
        } else {
            queryWrapper.orderByDesc("create_time");
        }
        return queryWrapper;
    }

    private void attachTags(List<Thing> things) {
        for (Thing thing : things) {
            QueryWrapper<ThingTag> thingTagQueryWrapper = new QueryWrapper<>();
            thingTagQueryWrapper.lambda().eq(ThingTag::getThingId, thing.getId());
            List<Long> tags = thingTagMapper.selectList(thingTagQueryWrapper).stream()
                    .map(ThingTag::getTagId)
                    .collect(Collectors.toList());
            thing.setTags(tags);
        }
    }

    @Override
    public void createThing(Thing thing) {
        System.out.println(thing);
        thing.setCreateTime(String.valueOf(System.currentTimeMillis()));

        if (thing.getPv() == null) {
            thing.setPv("0");
        }
        if (thing.getScore() == null) {
            thing.setScore("0");
        }
        if (thing.getWishCount() == null) {
            thing.setWishCount("0");
        }
        mapper.insert(thing);
        if (getSkuList(thing.getId()).isEmpty()) {
            ThingSku defaultSku = new ThingSku();
            defaultSku.setThingId(thing.getId());
            defaultSku.setSpecName("规格");
            defaultSku.setSpecValue("默认规格");
            defaultSku.setPrice(thing.getPrice());
            defaultSku.setStock(parseStock(thing.getRepertory()));
            defaultSku.setStatus(1);
            String now = new java.sql.Timestamp(System.currentTimeMillis()).toString();
            defaultSku.setCreateTime(now);
            defaultSku.setUpdateTime(now);
            thingSkuMapper.insert(defaultSku);
        }
        // 更新tag
        setThingTags(thing);
    }

    @Override
    public void deleteThing(String id) {
        if (id != null) {
            QueryWrapper<ThingSku> skuWrapper = new QueryWrapper<>();
            skuWrapper.eq("thing_id", Long.parseLong(id));
            thingSkuMapper.delete(skuWrapper);
        }
        mapper.deleteById(id);
        cacheService.evict("thing:detail:" + id);
    }

    @Override
    public void updateThing(Thing thing) {
        List<ThingSku> skus = getSkuList(thing.getId());
        if (!skus.isEmpty()) {
            int totalStock = skus.stream()
                    .map(ThingSku::getStock)
                    .filter(java.util.Objects::nonNull)
                    .mapToInt(Integer::intValue)
                    .sum();
            thing.setRepertory(String.valueOf(totalStock));
        }

        // 更新tag
        setThingTags(thing);

        mapper.updateById(thing);
    }

    @Override
    public Thing getThingById(String id) {
        Thing cached = cacheService.get("thing:detail:" + id, Thing.class);
        if (cached != null) {
            return cached;
        }
        Thing thing = mapper.selectById(id);
        if (thing != null) {
            thing.setSkus(getSkuList(thing.getId()));
            QueryWrapper<ThingImage> imageWrapper = new QueryWrapper<>();
            imageWrapper.eq("thing_id", thing.getId()).orderByAsc("sort_order");
            thing.setGallery(thingImageMapper.selectList(imageWrapper).stream()
                    .map(ThingImage::getImage)
                    .collect(Collectors.toList()));
            cacheService.put("thing:detail:" + id, thing, 5);
        }
        return thing;
    }

    @Override
    public List<ThingSku> getSkuList(Long thingId) {
        if (thingId == null) {
            return new ArrayList<>();
        }
        QueryWrapper<ThingSku> wrapper = new QueryWrapper<>();
        wrapper.eq("thing_id", thingId).orderByAsc("id");
        return thingSkuMapper.selectList(wrapper);
    }

    @Override
    public void saveSkus(Long thingId, List<ThingSku> skus) {
        if (thingId == null) {
            throw new RuntimeException("商品不存在");
        }
        List<ThingSku> existingSkus = getSkuList(thingId);
        Set<Long> submittedIds = new HashSet<>();
        int totalStock = 0;
        if (skus != null) {
            for (ThingSku sku : skus) {
                if (StringUtils.isBlank(sku.getSpecName()) || StringUtils.isBlank(sku.getSpecValue())) {
                    continue;
                }
                sku.setThingId(thingId);
                sku.setStatus(sku.getStatus() == null ? 1 : sku.getStatus());
                sku.setStock(sku.getStock() == null ? 0 : Math.max(0, sku.getStock()));
                String now = new java.sql.Timestamp(System.currentTimeMillis()).toString();
                sku.setUpdateTime(now);
                if (sku.getId() != null) {
                    thingSkuMapper.updateById(sku);
                    submittedIds.add(sku.getId());
                } else {
                    sku.setCreateTime(now);
                    thingSkuMapper.insert(sku);
                    submittedIds.add(sku.getId());
                }
                if (sku.getStatus() == 1) {
                    totalStock += sku.getStock();
                }
            }
        }
        for (ThingSku existing : existingSkus) {
            if (!submittedIds.contains(existing.getId()) && existing.getStatus() != null && existing.getStatus() == 1) {
                existing.setStatus(0);
                existing.setUpdateTime(new java.sql.Timestamp(System.currentTimeMillis()).toString());
                thingSkuMapper.updateById(existing);
            }
        }

        Thing thing = new Thing();
        thing.setId(thingId);
        thing.setRepertory(String.valueOf(totalStock));
        mapper.updateById(thing);
        cacheService.evict("thing:detail:" + thing.getId());
    }

    private int parseStock(String stock) {
        try {
            return Math.max(0, Integer.parseInt(stock == null ? "0" : stock));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // 心愿数加1
    @Override
    public void addWishCount(String thingId) {
        Thing thing = mapper.selectById(thingId);
        thing.setWishCount(String.valueOf(Integer.parseInt(thing.getWishCount()) + 1));
        mapper.updateById(thing);
    }

    // 收藏数加1
    @Override
    public void addCollectCount(String thingId) {
        Thing thing = mapper.selectById(thingId);
        thing.setCollectCount(String.valueOf(Integer.parseInt(thing.getCollectCount() == null ? "0" : thing.getCollectCount()) + 1));
        mapper.updateById(thing);
    }

    public void setThingTags(Thing thing) {
        // 删除tag
        Map<String, Object> map = new HashMap<>();
        map.put("thing_id", thing.getId());
        thingTagMapper.deleteByMap(map);
        // 新增tag
        if (thing.getTags() != null) {
            for (Long tag : thing.getTags()) {
                ThingTag thingTag = new ThingTag();
                thingTag.setThingId(thing.getId());
                thingTag.setTagId(tag);
                thingTagMapper.insert(thingTag);
            }
        }
    }

    private List<Long> collectCategoryIds(Long rootId) {
        List<Long> ids = new ArrayList<>();
        ids.add(rootId);
        List<Classification> children = classificationMapper.selectList(
                new QueryWrapper<Classification>().eq("parent_id", rootId));
        for (Classification child : children) {
            ids.add(child.getId());
            List<Classification> grandChildren = classificationMapper.selectList(
                    new QueryWrapper<Classification>().eq("parent_id", child.getId()));
            for (Classification grandChild : grandChildren) {
                ids.add(grandChild.getId());
            }
        }
        return ids;
    }

}
