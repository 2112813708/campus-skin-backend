package com.gk.study.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.gk.study.entity.UserProfileTag;
import com.gk.study.mapper.UserProfileTagMapper;
import com.gk.study.service.UserProfileService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class UserProfileServiceImpl implements UserProfileService {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserProfileTagMapper tagMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> rebuild(Long userId) {
        if (userId == null) {
            return Collections.emptyMap();
        }
        Map<Long, ProductMeta> products = loadProducts();
        Map<Long, Double> interest = new HashMap<>();
        Map<String, Double> tagScores = new HashMap<>();
        Map<String, Double> categoryScores = new HashMap<>();
        List<BigDecimal> prices = new ArrayList<>();
        String lastActive = null;

        List<Map<String, Object>> events = jdbcTemplate.queryForList(
                "select thing_id,event_type,metadata,event_time from b_user_behavior_event " +
                        "where user_id=? order by id desc limit 300",
                userId);
        for (Map<String, Object> row : events) {
            Long thingId = number(row.get("thing_id"));
            String eventType = string(row.get("event_type"));
            double weight = eventWeight(eventType);
            if (thingId != null && weight > 0) {
                interest.merge(thingId, weight, Double::sum);
                ProductMeta product = products.get(thingId);
                addProductSignals(product, weight, tagScores, categoryScores, prices);
            }
            if (lastActive == null && row.get("event_time") != null) {
                lastActive = String.valueOf(row.get("event_time"));
            }
        }

        List<Map<String, Object>> orders = jdbcTemplate.queryForList(
                "select thing_id,count,price,status,order_time from b_order where user_id=? " +
                        "and status in ('2','3','4','5','6') order by id desc limit 100",
                userId);
        for (Map<String, Object> row : orders) {
            Long thingId = number(row.get("thing_id"));
            if (thingId == null) {
                continue;
            }
            double amount = decimal(row.get("price"));
            double weight = 8.0 + Math.min(12.0, amount / 100.0);
            interest.merge(thingId, weight, Double::sum);
            addProductSignals(products.get(thingId), weight, tagScores, categoryScores, prices);
            if (amount > 0) {
                prices.add(BigDecimal.valueOf(amount));
            }
        }

        List<Map<String, Object>> collects = jdbcTemplate.queryForList(
                "select thing_id from b_thing_collect where user_id=? order by id desc limit 100",
                String.valueOf(userId));
        for (Map<String, Object> row : collects) {
            Long thingId = number(row.get("thing_id"));
            interest.merge(thingId, 5.0, Double::sum);
            addProductSignals(products.get(thingId), 5.0, tagScores, categoryScores, prices);
        }

        List<Map<String, Object>> wishes = jdbcTemplate.queryForList(
                "select thing_id from b_thing_wish where user_id=? order by id desc limit 100",
                String.valueOf(userId));
        for (Map<String, Object> row : wishes) {
            Long thingId = number(row.get("thing_id"));
            interest.merge(thingId, 3.5, Double::sum);
            addProductSignals(products.get(thingId), 3.5, tagScores, categoryScores, prices);
        }

        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("userId", userId);
        profile.put("interestItems", topKeys(interest, 12));
        profile.put("effectPreferences", topEntries(tagScores, 8));
        profile.put("categoryPreferences", topEntries(categoryScores, 6));
        profile.put("priceBand", priceBand(prices));
        profile.put("lastActiveTime", lastActive);
        profile.put("skinProfile", latestSkinProfile(userId));
        profile.put("activityLevel", activityLevel(lastActive, events.size()));
        profile.put("generatedAt", LocalDateTime.now().toString());

        replaceTags(userId, profile);
        return profile;
    }

    @Override
    public Map<String, Object> getProfile(Long userId) {
        List<UserProfileTag> tags = listTags(userId);
        if (tags.isEmpty()) {
            rebuild(userId);
            tags = listTags(userId);
        }
        Map<String, List<Map<String, Object>>> grouped = new LinkedHashMap<>();
        for (UserProfileTag tag : tags) {
            List<Map<String, Object>> list = grouped.computeIfAbsent(tag.tagType, key -> new ArrayList<>());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("value", tag.tagValue);
            row.put("score", tag.score);
            row.put("source", tag.source);
            row.put("expireTime", tag.expireTime);
            list.add(row);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("userId", userId);
        result.put("tags", grouped);
        result.put("generatedAt", tags.stream()
                .map(UserProfileTag::getUpdateTime)
                .filter(java.util.Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(null));
        return result;
    }

    @Override
    public List<UserProfileTag> listTags(Long userId) {
        QueryWrapper<UserProfileTag> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId)
                .and(w -> w.isNull("expire_time").or().gt("expire_time", LocalDateTime.now()))
                .orderByAsc("tag_type")
                .orderByDesc("score");
        return tagMapper.selectList(wrapper);
    }

    private Map<Long, ProductMeta> loadProducts() {
        Map<Long, ProductMeta> result = new HashMap<>();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select t.id,t.title,t.description,t.price,t.classification_id,c.title as category_title, " +
                        "coalesce(group_concat(tag.title separator ','),'') as tag_titles " +
                        "from b_thing t " +
                        "left join b_classification c on c.id=t.classification_id " +
                        "left join b_thing_tag tt on tt.thing_id=t.id " +
                        "left join b_tag tag on tag.id=tt.tag_id group by t.id");
        for (Map<String, Object> row : rows) {
            ProductMeta product = new ProductMeta();
            product.id = number(row.get("id"));
            product.title = string(row.get("title"));
            product.description = string(row.get("description"));
            product.price = decimal(row.get("price"));
            product.categoryId = number(row.get("classification_id"));
            product.categoryTitle = string(row.get("category_title"));
            product.tagTitles = split(row.get("tag_titles"));
            if (product.id != null) {
                result.put(product.id, product);
            }
        }
        return result;
    }

    private void addProductSignals(ProductMeta product, double weight,
                                   Map<String, Double> tagScores,
                                   Map<String, Double> categoryScores,
                                   List<BigDecimal> prices) {
        if (product == null) {
            return;
        }
        if (product.categoryId != null) {
            String key = product.categoryTitle + "#" + product.categoryId;
            categoryScores.merge(key, weight, Double::sum);
        }
        for (String tag : product.tagTitles) {
            tagScores.merge(tag, weight, Double::sum);
        }
        String text = (product.title + " " + product.description).toLowerCase();
        for (String keyword : Arrays.asList("控油", "保湿", "补水", "修护", "舒缓", "祛痘", "清洁", "防晒", "美白", "眼霜")) {
            if (text.contains(keyword)) {
                tagScores.merge(keyword, weight * 0.7, Double::sum);
            }
        }
        if (product.price > 0) {
            prices.add(BigDecimal.valueOf(product.price));
        }
    }

    private Map<String, Object> latestSkinProfile(Long userId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select skin_type,skin_score,oil_score,moisture_score,sensitivity_score," +
                        "acne_score,redness_score,pores_score,dark_circle_score,create_time " +
                        "from b_skin_report where user_id=? order by id desc limit 1",
                userId);
        return rows.isEmpty() ? Collections.emptyMap() : rows.get(0);
    }

    private void replaceTags(Long userId, Map<String, Object> profile) {
        List<UserProfileTag> tags = new ArrayList<>();
        Object skin = profile.get("skinProfile");
        if (skin instanceof Map) {
            Object skinType = ((Map<?, ?>) skin).get("skin_type");
            if (skinType != null) {
                tags.add(tag("SKIN", String.valueOf(skinType), 90, "skin_report"));
            }
        }
        Object effects = profile.get("effectPreferences");
        if (effects instanceof List) {
            for (Object item : (List<?>) effects) {
                if (item instanceof Map) {
                    Map<?, ?> map = (Map<?, ?>) item;
                    tags.add(tag("EFFECT", String.valueOf(map.get("key")), score(map.get("value")), "behavior"));
                }
            }
        }
        Object categories = profile.get("categoryPreferences");
        if (categories instanceof List) {
            for (Object item : (List<?>) categories) {
                if (item instanceof Map) {
                    Map<?, ?> map = (Map<?, ?>) item;
                    tags.add(tag("CATEGORY", String.valueOf(map.get("key")), score(map.get("value")), "behavior"));
                }
            }
        }
        Object band = profile.get("priceBand");
        if (band != null && !"未知".equals(String.valueOf(band))) {
            tags.add(tag("PRICE", String.valueOf(band), 60, "order_behavior"));
        }
        Object activity = profile.get("activityLevel");
        if (activity != null) {
            tags.add(tag("ACTIVITY", String.valueOf(activity), 60, "behavior"));
        }

        QueryWrapper<UserProfileTag> deleteWrapper = new QueryWrapper<>();
        deleteWrapper.eq("user_id", userId);
        tagMapper.delete(deleteWrapper);
        for (UserProfileTag item : tags) {
            item.setUserId(userId);
            item.setVersion(1);
            item.setExpireTime(LocalDateTime.now().plusDays(30).format(DATE_TIME));
            item.setUpdateTime(LocalDateTime.now().format(DATE_TIME));
            try {
                tagMapper.insert(item);
            } catch (Exception ignored) {
                // 同一批标签去重，不阻塞画像重算。
            }
        }
    }

    private UserProfileTag tag(String type, String value, int score, String source) {
        UserProfileTag tag = new UserProfileTag();
        tag.setTagType(type);
        tag.setTagValue(limit(value, 64));
        tag.setScore(score);
        tag.setSource(source);
        return tag;
    }

    private List<Map<String, Object>> topEntries(Map<String, Double> values, int limit) {
        return values.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .limit(limit)
                .map(entry -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("key", entry.getKey());
                    row.put("value", Math.round(entry.getValue() * 100.0) / 100.0);
                    return row;
                })
                .collect(java.util.stream.Collectors.toList());
    }

    private List<Long> topKeys(Map<Long, Double> values, int limit) {
        return values.entrySet().stream()
                .sorted(Map.Entry.<Long, Double>comparingByValue().reversed())
                .limit(limit)
                .map(Map.Entry::getKey)
                .collect(java.util.stream.Collectors.toList());
    }

    private String priceBand(List<BigDecimal> prices) {
        if (prices.isEmpty()) {
            return "未知";
        }
        double average = prices.stream().mapToDouble(BigDecimal::doubleValue).average().orElse(0);
        if (average < 100) {
            return "平价";
        }
        if (average < 200) {
            return "中端";
        }
        return "品质";
    }

    private String activityLevel(String lastActive, int eventCount) {
        if (lastActive == null || eventCount == 0) {
            return "低活跃";
        }
        long days = 999;
        try {
            Timestamp value = Timestamp.valueOf(lastActive);
            days = Math.max(0, (System.currentTimeMillis() - value.getTime()) / 86_400_000L);
        } catch (Exception ignored) {
        }
        if (days <= 7 && eventCount >= 20) {
            return "高活跃";
        }
        if (days <= 30) {
            return "普通";
        }
        return "流失风险";
    }

    private double eventWeight(String eventType) {
        if ("view".equals(eventType)) return 1.0;
        if ("search".equals(eventType) || "suggest".equals(eventType)) return 1.5;
        if ("collect".equals(eventType) || "uncollect".equals(eventType)) return 4.0;
        if ("cart_add".equals(eventType) || "cart_remove".equals(eventType)) return 4.5;
        if ("order_create".equals(eventType) || "pay".equals(eventType)) return 8.0;
        if ("comment".equals(eventType)) return 5.0;
        if ("skin_analyze".equals(eventType)) return 3.0;
        if ("recommend_click".equals(eventType)) return 2.5;
        if ("recommend_cart".equals(eventType)) return 5.0;
        if ("recommend_purchase".equals(eventType)) return 9.0;
        return 0.0;
    }

    private Set<String> split(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return Collections.emptySet();
        }
        Set<String> result = new LinkedHashSet<>();
        for (String item : String.valueOf(value).split(",")) {
            if (!item.trim().isEmpty()) {
                result.add(item.trim());
            }
        }
        return result;
    }

    private Long number(Object value) {
        if (value == null) return null;
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (Exception e) {
            return null;
        }
    }

    private String string(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private double decimal(Object value) {
        if (value == null) return 0;
        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (Exception e) {
            return 0;
        }
    }

    private int score(Object value) {
        try {
            return Math.max(1, Math.min(100, (int) Math.round(Double.parseDouble(String.valueOf(value)) * 4)));
        } catch (Exception e) {
            return 50;
        }
    }

    private String limit(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static final class ProductMeta {
        Long id;
        String title;
        String description;
        double price;
        Long categoryId;
        String categoryTitle;
        Set<String> tagTitles = Collections.emptySet();
    }
}
