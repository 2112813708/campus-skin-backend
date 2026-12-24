package com.gk.study.service.impl;

import com.gk.study.entity.SkinReport;
import com.gk.study.entity.Thing;
import com.gk.study.service.RecommendationService;
import com.gk.study.service.UserBehaviorService;
import com.gk.study.service.UserProfileService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class RecommendationServiceImpl implements RecommendationService {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserProfileService userProfileService;

    @Autowired
    private UserBehaviorService userBehaviorService;

    @Override
    public Map<String, Object> recommend(Long userId, String anonymousId, String scene, int limit,
                                         boolean recordExposure) {
        int size = Math.max(1, Math.min(limit, 24));
        List<ProductMeta> all = loadCandidates();
        Set<Long> interacted = loadInteractedThings(userId, anonymousId);
        Map<String, Double> categoryScores = new HashMap<>();
        Map<String, Double> tagScores = new HashMap<>();
        Map<String, String> reasonSeeds = new LinkedHashMap<>();
        String experimentGroup = experimentGroup(userId, anonymousId);
        boolean treatment = "TREATMENT_PROFILE".equals(experimentGroup);
        String strategy = treatment ? "AB_TREATMENT_PROFILE_CONTENT_V1" : "AB_CONTROL_POPULAR_V1";
        Map<Long, Double> collaborativeScores = treatment && userId != null
                ? collaborativeScores(userId)
                : Collections.emptyMap();

        if (treatment && userId != null) {
            Map<String, Object> profile = userProfileService.getProfile(userId);
            Object tags = profile.get("tags");
            if (tags instanceof Map) {
                collectTagScores((Map<?, ?>) tags, categoryScores, tagScores, reasonSeeds);
            }
        }

        String skinType = treatment ? latestSkinType(userId) : null;
        List<ScoredProduct> scored = new ArrayList<>();
        for (ProductMeta product : all) {
            if (interacted.contains(product.id)) {
                continue;
            }
            double score = popularityScore(product);
            List<String> reasons = new ArrayList<>();
            for (String tag : product.tags) {
                Double preference = tagScores.get(tag);
                if (preference != null) {
                    score += preference * 2.2;
                    reasons.add("你可能偏好" + tag + "类功效");
                }
            }
            Double categoryPreference = categoryScores.get(categoryKey(product));
            if (categoryPreference != null) {
                score += categoryPreference * 1.2;
                reasons.add("你近期关注" + product.categoryTitle);
            }
            Double collaborativeScore = collaborativeScores.get(product.id);
            if (collaborativeScore != null && collaborativeScore > 0) {
                score += Math.log1p(collaborativeScore) * 3.2;
                reasons.add("与你近期关注商品形成关联的用户，也经常浏览或购买该商品");
            }
            if (StringUtils.hasText(skinType)) {
                String text = (product.title + " " + product.description + " " + String.join(",", product.tags)).toLowerCase();
                for (String keyword : skinKeywords(skinType)) {
                    if (text.contains(keyword)) {
                        score += 28;
                        reasons.add("肤质报告为" + skinType + "，该商品相关描述包含“" + keyword + "”");
                        break;
                    }
                }
            }
            if (reasons.isEmpty()) {
                reasons.add(product.salesCount > 20 ? "近期热销且库存充足" : "根据当前热门商品为你补充推荐");
            }
            unique(reasons);
            scored.add(new ScoredProduct(product, score, reasons));
        }

        if (scored.isEmpty()) {
            for (ProductMeta product : all) {
                scored.add(new ScoredProduct(product, popularityScore(product),
                        Collections.singletonList("热门商品推荐")));
            }
        }

        scored.sort(Comparator.comparingDouble((ScoredProduct item) -> item.score).reversed());
        List<ScoredProduct> diversified = diversify(scored, size);
        String requestId = "REC" + UUID.randomUUID().toString().replace("-", "").substring(0, 20).toUpperCase();
        List<Thing> items = new ArrayList<>();
        for (int i = 0; i < diversified.size(); i++) {
            ScoredProduct item = diversified.get(i);
            Thing thing = item.product.toThing();
            thing.setRecommendationReason(String.join("；", item.reasons));
            thing.setRecommendationScore(Math.round(item.score * 100.0) / 100.0);
            thing.setRecommendationStrategy(strategy);
            items.add(thing);
            if (recordExposure) {
                recordExposure(requestId, userId, anonymousId, item.product.id, i + 1, strategy,
                        thing.getRecommendationReason());
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("requestId", requestId);
        result.put("strategy", strategy);
        result.put("experimentGroup", experimentGroup);
        result.put("scene", scene == null ? "GENERAL" : scene);
        result.put("items", items);
        result.put("algorithm", treatment
                ? "内容画像召回 + ItemCF用户行为协同 + 热度排序 + 库存过滤"
                : "热门基线 + 库存过滤");
        return result;
    }

    @Override
    public Map<String, Object> recommendForSkin(Long userId, SkinReport report, int limit) {
        Map<String, Object> base = recommend(userId, null, "SKIN_REPORT", limit, true);
        @SuppressWarnings("unchecked")
        List<Thing> items = (List<Thing>) base.get("items");
        if (report != null) {
            String skinType = report.getSkinType() == null ? "未知" : report.getSkinType();
            for (Thing item : items) {
                String reason = item.getRecommendationReason();
                String prefix = "肤质报告为" + skinType;
                if (!StringUtils.hasText(reason)) {
                    item.setRecommendationReason(prefix);
                } else if (!reason.startsWith(prefix)) {
                    item.setRecommendationReason(prefix + "；" + reason);
                }
                item.setRecommendationStrategy("skin_profile_rules_v2");
            }
            base.put("strategy", "skin_profile_rules_v2");
        }
        return base;
    }

    @Override
    public void feedback(String requestId, Long thingId, String eventType, double reward) {
        if (!StringUtils.hasText(requestId) || thingId == null || !StringUtils.hasText(eventType)) {
            return;
        }
        jdbcTemplate.update(
                "insert into b_recommend_feedback(request_id,thing_id,event_type,reward,create_time) " +
                        "values(?,?,?,?,now())",
                requestId, thingId, eventType.toUpperCase(), reward);
        jdbcTemplate.update(
                "insert into b_user_behavior_event(user_id,anonymous_id,event_type,thing_id,scene,source,request_id,metadata,event_time) " +
                        "select user_id,anonymous_id,?,?,?,?,?,?,now() from b_recommend_exposure " +
                        "where request_id=? and thing_id=? limit 1",
                "recommend_" + eventType.toLowerCase(), thingId, "RECOMMENDATION", "feedback",
                requestId, "reward=" + reward, requestId, thingId);
    }

    private void collectTagScores(Map<?, ?> tags,
                                  Map<String, Double> categoryScores,
                                  Map<String, Double> tagScores,
                                  Map<String, String> reasonSeeds) {
        Object effects = tags.get("EFFECT");
        if (effects instanceof List) {
            for (Object row : (List<?>) effects) {
                if (row instanceof Map) {
                    Map<?, ?> map = (Map<?, ?>) row;
                    String value = String.valueOf(map.get("value"));
                    double score = parseDouble(map.get("score"));
                    tagScores.merge(value, score, Double::sum);
                    reasonSeeds.putIfAbsent("EFFECT", value);
                }
            }
        }
        Object categories = tags.get("CATEGORY");
        if (categories instanceof List) {
            for (Object row : (List<?>) categories) {
                if (row instanceof Map) {
                    Map<?, ?> map = (Map<?, ?>) row;
                    String value = String.valueOf(map.get("value"));
                    double score = parseDouble(map.get("score"));
                    categoryScores.merge(value, score, Double::sum);
                }
            }
        }
    }

    private List<ProductMeta> loadCandidates() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select t.id,t.title,t.cover,t.description,t.price,t.status,t.create_time,t.repertory," +
                        "t.score,t.pv,t.recommend_count,t.wish_count,t.collect_count,t.sales_count," +
                        "t.classification_id,c.title as category_title," +
                        "coalesce(group_concat(tag.title separator ','),'') as tag_titles " +
                        "from b_thing t " +
                        "left join b_classification c on c.id=t.classification_id " +
                        "left join b_thing_tag tt on tt.thing_id=t.id " +
                        "left join b_tag tag on tag.id=tt.tag_id " +
                        "where t.status='0' group by t.id limit 500");
        List<ProductMeta> result = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            ProductMeta item = new ProductMeta();
            item.id = number(row.get("id"));
            item.title = string(row.get("title"));
            item.cover = string(row.get("cover"));
            item.description = string(row.get("description"));
            item.price = string(row.get("price"));
            item.status = string(row.get("status"));
            item.createTime = string(row.get("create_time"));
            item.repertory = string(row.get("repertory"));
            item.score = string(row.get("score"));
            item.pv = number(row.get("pv"));
            item.recommendCount = string(row.get("recommend_count"));
            item.wishCount = string(row.get("wish_count"));
            item.collectCount = string(row.get("collect_count"));
            item.salesCount = number(row.get("sales_count"));
            item.classificationId = number(row.get("classification_id"));
            item.categoryTitle = string(row.get("category_title"));
            item.tags = split(row.get("tag_titles"));
            result.add(item);
        }
        return result;
    }

    private Set<Long> loadInteractedThings(Long userId, String anonymousId) {
        if (userId == null && !StringUtils.hasText(anonymousId)) {
            return Collections.emptySet();
        }
        String column = userId != null ? "user_id" : "anonymous_id";
        Object value = userId != null ? userId : anonymousId;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select distinct thing_id from b_user_behavior_event where " + column
                        + "=? and thing_id is not null and event_type in " +
                        "('view','collect','cart_add','order_create','pay','comment'," +
                        "'recommend_click','recommend_cart','recommend_purchase') " +
                        "and event_time>=date_sub(now(),interval 180 day) limit 300",
                value);
        Set<Long> result = new LinkedHashSet<>();
        for (Map<String, Object> row : rows) {
            Long id = number(row.get("thing_id"));
            if (id != null) {
                result.add(id);
            }
        }
        return result;
    }

    private Map<Long, Double> collaborativeScores(Long userId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select e2.thing_id,sum(" +
                        "case e1.event_type when 'pay' then 5 when 'order_create' then 4 " +
                        "when 'cart_add' then 3 when 'collect' then 2 else 1 end * " +
                        "case e2.event_type when 'pay' then 5 when 'order_create' then 4 " +
                        "when 'cart_add' then 3 when 'collect' then 2 else 1 end" +
                        ") as collaborative_score " +
                        "from b_user_behavior_event e1 " +
                        "join b_user_behavior_event e2 on e2.user_id=e1.user_id " +
                        "and e2.thing_id is not null and e2.thing_id<>e1.thing_id " +
                        "where e1.user_id=? and e1.thing_id is not null " +
                        "and e1.event_time>=date_sub(now(),interval 180 day) " +
                        "and e2.event_time>=date_sub(now(),interval 180 day) " +
                        "group by e2.thing_id order by collaborative_score desc limit 100",
                userId);
        Map<Long, Double> result = new HashMap<>();
        for (Map<String, Object> row : rows) {
            result.put(number(row.get("thing_id")), parseDouble(row.get("collaborative_score")));
        }
        return result;
    }

    private String latestSkinType(Long userId) {
        if (userId == null) {
            return null;
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select skin_type from b_skin_report where user_id=? order by id desc limit 1",
                userId);
        return rows.isEmpty() ? null : string(rows.get(0).get("skin_type"));
    }

    private String experimentGroup(Long userId, String anonymousId) {
        String key = userId != null ? "u:" + userId : "a:" + (anonymousId == null ? "guest" : anonymousId);
        int bucket = Math.floorMod(key.hashCode(), 100);
        return bucket < 50 ? "CONTROL_POPULAR" : "TREATMENT_PROFILE";
    }

    private List<String> skinKeywords(String skinType) {
        if (skinType == null) {
            return Collections.emptyList();
        }
        if (skinType.contains("油")) {
            return java.util.Arrays.asList("控油", "清爽", "清洁", "泥膜");
        }
        if (skinType.contains("干")) {
            return java.util.Arrays.asList("补水", "保湿", "滋润", "修护");
        }
        if (skinType.contains("敏感")) {
            return java.util.Arrays.asList("温和", "舒缓", "修护", "敏感");
        }
        return java.util.Arrays.asList("保湿", "修护", "防晒");
    }

    private List<ScoredProduct> diversify(List<ScoredProduct> scored, int size) {
        List<ScoredProduct> result = new ArrayList<>();
        Set<Long> usedCategories = new LinkedHashSet<>();
        for (ScoredProduct item : scored) {
            if (result.size() >= size) break;
            if (!usedCategories.contains(item.product.classificationId) || result.size() < size / 2) {
                result.add(item);
                usedCategories.add(item.product.classificationId);
            }
        }
        for (ScoredProduct item : scored) {
            if (result.size() >= size) break;
            if (!result.contains(item)) {
                result.add(item);
            }
        }
        return result;
    }

    private void recordExposure(String requestId, Long userId, String anonymousId, Long thingId,
                                int rank, String strategy, String reason) {
        jdbcTemplate.update(
                "insert into b_recommend_exposure(request_id,user_id,anonymous_id,thing_id,rank_no,strategy,reason,create_time) " +
                        "values(?,?,?,?,?,?,?,now())",
                requestId, userId, anonymousId, thingId, rank, strategy, limit(reason, 255));
    }

    private double popularityScore(ProductMeta product) {
        return Math.log10(Math.max(1, product.pv)) * 6
                + Math.log10(Math.max(1, product.salesCount)) * 10
                + parseDouble(product.score) * 2;
    }

    private String categoryKey(ProductMeta product) {
        return product.categoryTitle + "#" + (product.classificationId == null ? "0" : product.classificationId);
    }

    private void unique(List<String> values) {
        LinkedHashSet<String> unique = new LinkedHashSet<>(values);
        values.clear();
        values.addAll(unique);
    }

    private Long number(Object value) {
        if (value == null) return 0L;
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (Exception e) {
            return 0L;
        }
    }

    private String string(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private double parseDouble(Object value) {
        if (value == null) return 0;
        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (Exception e) {
            return 0;
        }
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

    private String limit(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static final class ProductMeta {
        Long id;
        String title;
        String cover;
        String description;
        String price;
        String status;
        String createTime;
        String repertory;
        String score;
        Long pv;
        String recommendCount;
        String wishCount;
        String collectCount;
        Long salesCount;
        Long classificationId;
        String categoryTitle;
        Set<String> tags = Collections.emptySet();

        Thing toThing() {
            Thing thing = new Thing();
            thing.setId(id);
            thing.setTitle(title);
            thing.setCover(cover);
            thing.setDescription(description);
            thing.setPrice(price);
            thing.setStatus(status);
            thing.setCreateTime(createTime);
            thing.setRepertory(repertory);
            thing.setScore(score);
            thing.setPv(String.valueOf(pv));
            thing.setRecommendCount(recommendCount);
            thing.setWishCount(wishCount);
            thing.setCollectCount(collectCount);
            thing.setSalesCount(salesCount == null ? 0 : salesCount.intValue());
            thing.setClassificationId(classificationId);
            return thing;
        }
    }

    private static final class ScoredProduct {
        final ProductMeta product;
        final double score;
        final List<String> reasons;

        ScoredProduct(ProductMeta product, double score, List<String> reasons) {
            this.product = product;
            this.score = score;
            this.reasons = reasons;
        }
    }
}
