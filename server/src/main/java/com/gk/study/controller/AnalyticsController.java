package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.utils.DataScopeUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/analytics")
public class AnalyticsController {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/dashboard")
    public APIResponse dashboard() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("funnel", funnel());
        result.put("inventory", inventory());
        result.put("recommendation", recommendationMetrics());
        result.put("operations", operations());
        result.put("channels", channelMetrics());
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", result);
    }

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/marketing-roi")
    public APIResponse marketingRoi() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select p.id,p.name,p.type,p.spend_budget,p.actual_spend," +
                        "count(o.id) as order_count,count(distinct o.user_id) as user_count," +
                        "coalesce(sum(cast(o.price as decimal(12,2))),0) as sales_amount," +
                        "coalesce(sum(o.promotion_discount),0) as discount_amount," +
                        "coalesce(sum(o.gross_profit),0) as gross_profit " +
                        "from b_promotion p left join b_order o on o.promotion_id=p.id " +
                        "and o.status in ('2','3','4','5','6') group by p.id order by p.id desc");
        for (Map<String, Object> row : rows) {
            java.math.BigDecimal spend = decimal(row.get("actual_spend"));
            java.math.BigDecimal discount = decimal(row.get("discount_amount"));
            java.math.BigDecimal gross = decimal(row.get("gross_profit"));
            java.math.BigDecimal cost = spend.add(discount);
            java.math.BigDecimal net = gross.subtract(cost);
            row.put("marketingCost", cost);
            row.put("netReturn", net);
            row.put("roi", divide(net.multiply(java.math.BigDecimal.valueOf(100)), cost));
        }
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", rows);
    }

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/segments")
    public APIResponse segments() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("tagDistribution", jdbcTemplate.queryForList(
                "select tag_type,tag_value,count(*) as user_count,avg(score) as average_score " +
                        "from b_user_profile_tag group by tag_type,tag_value " +
                        "order by tag_type,user_count desc"));
        result.put("valueSegments", jdbcTemplate.queryForList(
                "select case when coalesce(growth_value,0)>=1000 then '高价值' " +
                        "when coalesce(growth_value,0)>=300 then '成长型' else '潜力型' end as segment," +
                        "count(*) as user_count from b_user where role='1' group by segment order by user_count desc"));
        result.put("lifecycle", jdbcTemplate.queryForList(
                "select case when last_seen is null then '未活跃' " +
                        "when last_seen >= date_sub(now(),interval 7 day) then '高活跃' " +
                        "when last_seen >= date_sub(now(),interval 30 day) then '普通活跃' else '流失风险' end as lifecycle," +
                        "count(*) as user_count from (" +
                        "select u.id,max(e.event_time) as last_seen from b_user u " +
                        "left join b_user_behavior_event e on e.user_id=u.id where u.role='1' group by u.id) x " +
                        "group by lifecycle order by user_count desc"));
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", result);
    }

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/reports")
    public APIResponse reports(@RequestParam(defaultValue = "30") Integer limit) {
        int size = Math.max(1, Math.min(limit == null ? 30 : limit, 365));
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", jdbcTemplate.queryForList(
                "select * from b_business_report order by report_date desc limit " + size));
    }

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/reports/generate")
    public APIResponse generateReport(@RequestParam(required = false) String date) {
        return new APIResponse(ResponeCode.SUCCESS, "报表生成成功", generateBusinessReport(date));
    }

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/forecast")
    public APIResponse forecast(@RequestParam(defaultValue = "7") Integer horizonDays) {
        int horizon = Math.max(1, Math.min(horizonDays == null ? 7 : horizonDays, 30));
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select t.id,t.title,t.repertory,t.cost_price,t.price," +
                        "coalesce(sum(case when date(from_unixtime(cast(o.order_time as unsigned)/1000)) " +
                        ">= date_sub(curdate(),interval 7 day) then cast(o.count as unsigned) else 0 end),0) last7," +
                        "coalesce(sum(case when date(from_unixtime(cast(o.order_time as unsigned)/1000)) " +
                        ">= date_sub(curdate(),interval 14 day) then cast(o.count as unsigned) else 0 end),0) last14," +
                        "coalesce(sum(case when date(from_unixtime(cast(o.order_time as unsigned)/1000)) " +
                        ">= date_sub(curdate(),interval 30 day) then cast(o.count as unsigned) else 0 end),0) last30," +
                        "coalesce(sum(case when date(from_unixtime(cast(o.order_time as unsigned)/1000)) " +
                        "between date_sub(curdate(),interval 13 day) and date_sub(curdate(),interval 7 day) " +
                        "then cast(o.count as unsigned) else 0 end),0) previous7 " +
                        "from b_thing t left join b_order o on o.thing_id=cast(t.id as char) " +
                        "and o.status in ('2','3','4','5','6') " +
                        "and date(from_unixtime(cast(o.order_time as unsigned)/1000)) " +
                        ">= date_sub(curdate(),interval 30 day) " +
                        "where t.status='0' group by t.id,t.title,t.repertory,t.cost_price,t.price");
        List<Map<String, Object>> items = new ArrayList<>();
        long totalForecast = 0;
        long totalReplenishment = 0;
        int urgentCount = 0;
        for (Map<String, Object> row : rows) {
            double last7 = number(row.get("last7"));
            double last14 = number(row.get("last14"));
            double last30 = number(row.get("last30"));
            double previous7 = number(row.get("previous7"));
            double weightedDaily = (last7 / 7.0) * 0.5 + (last14 / 14.0) * 0.3 + (last30 / 30.0) * 0.2;
            double currentDaily = last7 / 7.0;
            double previousDaily = previous7 / 7.0;
            double trendPct = previousDaily <= 0
                    ? (currentDaily > 0 ? 100.0 : 0.0)
                    : (currentDaily - previousDaily) * 100.0 / previousDaily;
            double trendFactor = 1.0 + Math.max(-0.2, Math.min(0.5, trendPct / 100.0));
            int forecastUnits = Math.max(0, (int) Math.ceil(weightedDaily * horizon * trendFactor));
            int safetyUnits = Math.max(0, (int) Math.ceil(weightedDaily * 3));
            int stock = (int) number(row.get("repertory"));
            int suggested = Math.max(0, forecastUnits + safetyUnits - stock);
            double daysOfSupply = weightedDaily <= 0
                    ? (stock > 0 ? 999.0 : 0.0)
                    : Math.round(stock / weightedDaily * 10.0) / 10.0;
            String urgency = suggested > 0 && daysOfSupply <= 3
                    ? "URGENT"
                    : suggested > 0 && daysOfSupply <= 7 ? "HIGH" : suggested > 0 ? "MEDIUM" : "NORMAL";
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.get("id"));
            item.put("title", row.get("title"));
            item.put("stock", stock);
            item.put("last7Sales", (long) last7);
            item.put("last30Sales", (long) last30);
            item.put("weightedDailySales", Math.round(weightedDaily * 100.0) / 100.0);
            item.put("trendPct", Math.round(trendPct * 10.0) / 10.0);
            item.put("forecastUnits", forecastUnits);
            item.put("safetyUnits", safetyUnits);
            item.put("suggestedReplenishment", suggested);
            item.put("daysOfSupply", daysOfSupply);
            item.put("urgency", urgency);
            items.add(item);
            totalForecast += forecastUnits;
            totalReplenishment += suggested;
            if ("URGENT".equals(urgency)) urgentCount++;
        }
        items.sort(Comparator
                .comparingInt((Map<String, Object> row) -> urgencyRank(text(row.get("urgency"))))
                .thenComparing((Map<String, Object> row) -> number(row.get("suggestedReplenishment")),
                        Comparator.reverseOrder()));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("horizonDays", horizon);
        result.put("productCount", items.size());
        result.put("forecastUnits", totalForecast);
        result.put("suggestedReplenishmentUnits", totalReplenishment);
        result.put("urgentCount", urgentCount);
        result.put("items", items);
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", result);
    }

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/campaigns")
    public APIResponse campaigns() {
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", jdbcTemplate.queryForList(
                "select c.*,u.username as creator_name from b_user_segment_campaign c " +
                        "left join b_user u on u.id=c.created_by order by c.id desc limit 100"));
    }

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/campaigns/save")
    public APIResponse saveCampaign(@RequestBody Map<String, Object> body,
                                    HttpServletRequest request) {
        Long id = longValue(body.get("id"));
        String name = text(body.get("name"));
        String segmentType = text(body.get("segmentType"));
        String segmentValue = text(body.get("segmentValue"));
        String content = text(body.get("content"));
        if (name == null || name.trim().isEmpty()
                || segmentType == null || segmentType.trim().isEmpty()
                || segmentValue == null || segmentValue.trim().isEmpty()
                || content == null || content.trim().isEmpty()) {
            return new APIResponse(ResponeCode.FAIL, "活动名称、用户分组和触达内容不能为空");
        }
        int targetCount = targetUserIds(segmentType, segmentValue).size();
        if (id == null) {
            jdbcTemplate.update(
                    "insert into b_user_segment_campaign(name,segment_type,segment_value,channel,content," +
                            "status,target_count,sent_count,created_by,create_time) " +
                            "values(?,?,?,?,?,'DRAFT',?,0,?,now())",
                    name.trim(), segmentType.trim().toUpperCase(), segmentValue.trim(),
                    text(body.get("channel")) == null ? "IN_APP" : text(body.get("channel")),
                    content.trim(), targetCount, parseLong(DataScopeUtils.getOperatorId(request)));
        } else {
            Map<String, Object> existing = jdbcTemplate.queryForMap(
                    "select status from b_user_segment_campaign where id=?", id);
            if ("SENT".equals(text(existing.get("status")))) {
                return new APIResponse(ResponeCode.FAIL, "已发送活动不可编辑");
            }
            jdbcTemplate.update(
                    "update b_user_segment_campaign set name=?,segment_type=?,segment_value=?,channel=?," +
                            "content=?,target_count=? where id=?",
                    name.trim(), segmentType.trim().toUpperCase(), segmentValue.trim(),
                    text(body.get("channel")) == null ? "IN_APP" : text(body.get("channel")),
                    content.trim(), targetCount, id);
        }
        return new APIResponse(ResponeCode.SUCCESS, "保存成功", targetCount);
    }

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/campaigns/preview")
    public APIResponse previewCampaign(@RequestBody Map<String, Object> body) {
        List<Long> userIds = targetUserIds(text(body.get("segmentType")), text(body.get("segmentValue")));
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", userIds.size());
    }

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/campaigns/send")
    @Transactional(rollbackFor = Exception.class)
    public APIResponse sendCampaign(@RequestParam Long id) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select * from b_user_segment_campaign where id=? limit 1", id);
        if (rows.isEmpty()) {
            return new APIResponse(ResponeCode.FAIL, "用户触达活动不存在");
        }
        Map<String, Object> campaign = rows.get(0);
        if ("SENT".equals(text(campaign.get("status")))) {
            return new APIResponse(ResponeCode.FAIL, "活动已经发送");
        }
        List<Long> userIds = targetUserIds(
                text(campaign.get("segment_type")), text(campaign.get("segment_value")));
        if (!userIds.isEmpty()) {
            List<Object[]> batchArgs = new ArrayList<>();
            for (Long userId : userIds) {
                batchArgs.add(new Object[]{
                        userId,
                        text(campaign.get("name")),
                        text(campaign.get("content")),
                        "CAMPAIGN"
                });
            }
            jdbcTemplate.batchUpdate(
                    "insert into b_notification(user_id,title,content,type,is_read,create_time) " +
                            "values(?,?,?,?,0,now())",
                    batchArgs);
        }
        jdbcTemplate.update(
                "update b_user_segment_campaign set status='SENT',target_count=?,sent_count=?," +
                        "sent_time=now() where id=?",
                userIds.size(), userIds.size(), id);
        return new APIResponse(ResponeCode.SUCCESS, "触达已发送", userIds.size());
    }

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/alerts/rules")
    public APIResponse alertRules() {
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", jdbcTemplate.queryForList(
                "select * from b_business_alert_rule order by id"));
    }

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/alerts/rule/save")
    public APIResponse saveAlertRule(@RequestBody Map<String, Object> body) {
        Long id = longValue(body.get("id"));
        String operator = text(body.get("operator"));
        BigDecimal threshold = decimal(body.get("thresholdValue"));
        if (id == null || (!"<".equals(operator) && !"<=".equals(operator)
                && !">".equals(operator) && !">=".equals(operator))) {
            return new APIResponse(ResponeCode.FAIL, "预警规则参数不正确");
        }
        jdbcTemplate.update(
                "update b_business_alert_rule set metric_name=?,operator=?,threshold_value=?,enabled=? where id=?",
                text(body.get("metricName")), operator, threshold,
                intValue(body.get("enabled")) != null && intValue(body.get("enabled")) == 1 ? 1 : 0,
                id);
        return new APIResponse(ResponeCode.SUCCESS, "规则已保存");
    }

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/alerts/logs")
    public APIResponse alertLogs(@RequestParam(defaultValue = "100") Integer limit) {
        int size = Math.max(1, Math.min(limit == null ? 100 : limit, 500));
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", jdbcTemplate.queryForList(
                "select l.*,r.metric_name,u.username as ack_user_name from b_business_alert_log l " +
                        "left join b_business_alert_rule r on r.id=l.rule_id " +
                        "left join b_user u on u.id=l.ack_by " +
                        "order by l.acknowledged asc,l.id desc limit " + size));
    }

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/alerts/logs/ack")
    public APIResponse acknowledgeAlert(@RequestParam Long id, HttpServletRequest request) {
        jdbcTemplate.update(
                "update b_business_alert_log set acknowledged=1,ack_by=?,ack_time=now() " +
                        "where id=? and acknowledged=0",
                parseLong(DataScopeUtils.getOperatorId(request)), id);
        return new APIResponse(ResponeCode.SUCCESS, "已确认");
    }

    @Scheduled(cron = "0 0/30 * * * ?")
    public void evaluateBusinessAlerts() {
        List<Map<String, Object>> rules = jdbcTemplate.queryForList(
                "select * from b_business_alert_rule where enabled=1");
        for (Map<String, Object> rule : rules) {
            String metricCode = text(rule.get("metric_code"));
            BigDecimal current = alertMetricValue(metricCode);
            if (current == null) continue;
            BigDecimal threshold = decimal(rule.get("threshold_value"));
            if (!compare(current, text(rule.get("operator")), threshold)) continue;
            Object lastTriggered = rule.get("last_triggered_time");
            if (lastTriggered instanceof Date
                    && ((Date) lastTriggered).after(new Date(System.currentTimeMillis() - 6 * 60 * 60 * 1000L))) {
                continue;
            }
            String message = text(rule.get("metric_name")) + "当前为 " + current.stripTrailingZeros().toPlainString()
                    + "，已触发 " + text(rule.get("operator")) + " " + threshold.stripTrailingZeros().toPlainString();
            jdbcTemplate.update(
                    "insert into b_business_alert_log(rule_id,metric_code,metric_value,message,create_time) " +
                            "values(?,?,?,?,now())",
                    rule.get("id"), metricCode, current, message);
            jdbcTemplate.update(
                    "update b_business_alert_rule set last_triggered_time=now() where id=?",
                    rule.get("id"));
        }
    }

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/alerts/evaluate")
    public APIResponse evaluateAlertsNow() {
        evaluateBusinessAlerts();
        return new APIResponse(ResponeCode.SUCCESS, "预警检查已完成");
    }

    private BigDecimal alertMetricValue(String metricCode) {
        if ("daily_sales".equals(metricCode)) {
            return jdbcTemplate.queryForObject(
                    "select coalesce(sum(cast(price as decimal(12,2))),0) from b_order " +
                            "where status in ('2','3','4','5','6') " +
                            "and date(from_unixtime(cast(order_time as unsigned)/1000))=curdate()",
                    BigDecimal.class);
        }
        if ("daily_gross_margin".equals(metricCode)) {
            Map<String, Object> sums = jdbcTemplate.queryForMap(
                    "select coalesce(sum(cast(price as decimal(12,2))),0) sales," +
                            "coalesce(sum(gross_profit),0) gross from b_order " +
                            "where status in ('2','3','4','5','6') " +
                            "and date(from_unixtime(cast(order_time as unsigned)/1000))=curdate()");
            BigDecimal sales = decimal(sums.get("sales"));
            if (sales.compareTo(BigDecimal.ZERO) <= 0) return null;
            return decimal(sums.get("gross")).multiply(BigDecimal.valueOf(100))
                    .divide(sales, 2, RoundingMode.HALF_UP);
        }
        if ("low_stock_count".equals(metricCode)) {
            return BigDecimal.valueOf(count(
                    "select count(*) from b_thing where status='0' " +
                            "and cast(coalesce(nullif(repertory,''),'0') as signed)<=20"));
        }
        if ("overdue_after_sale".equals(metricCode)) {
            return BigDecimal.valueOf(count(
                    "select count(*) from b_after_sale where status='PENDING' " +
                            "and due_time is not null and due_time<now()"));
        }
        return null;
    }

    private boolean compare(BigDecimal current, String operator, BigDecimal threshold) {
        int value = current.compareTo(threshold);
        if ("<".equals(operator)) return value < 0;
        if ("<=".equals(operator)) return value <= 0;
        if (">".equals(operator)) return value > 0;
        if (">=".equals(operator)) return value >= 0;
        return false;
    }

    private List<Long> targetUserIds(String segmentType, String segmentValue) {
        String type = segmentType == null ? "" : segmentType.trim().toUpperCase();
        String value = segmentValue == null ? "" : segmentValue.trim();
        if ("ALL".equals(type)) {
            return jdbcTemplate.queryForList("select id from b_user where role='1'", Long.class);
        }
        if ("VALUE".equals(type)) {
            String condition;
            if ("HIGH".equalsIgnoreCase(value)) {
                condition = "coalesce(growth_value,0)>=1000";
            } else if ("GROWTH".equalsIgnoreCase(value)) {
                condition = "coalesce(growth_value,0)>=300 and coalesce(growth_value,0)<1000";
            } else {
                condition = "coalesce(growth_value,0)<300";
            }
            return jdbcTemplate.queryForList(
                    "select id from b_user where role='1' and " + condition, Long.class);
        }
        if ("LIFECYCLE".equals(type)) {
            String having;
            if ("HIGH_ACTIVE".equalsIgnoreCase(value)) {
                having = "having last_seen>=date_sub(now(),interval 7 day)";
            } else if ("NORMAL_ACTIVE".equalsIgnoreCase(value)) {
                having = "having last_seen<date_sub(now(),interval 7 day) " +
                        "and last_seen>=date_sub(now(),interval 30 day)";
            } else if ("CHURN_RISK".equalsIgnoreCase(value)) {
                having = "having last_seen<date_sub(now(),interval 30 day)";
            } else {
                having = "having last_seen is null";
            }
            return jdbcTemplate.queryForList(
                    "select id from (select u.id,max(e.event_time) as last_seen from b_user u " +
                            "left join b_user_behavior_event e on e.user_id=u.id " +
                            "where u.role='1' group by u.id " + having + ") x", Long.class);
        }
        if ("TAG".equals(type)) {
            String[] parts = value.split("\\|", 2);
            if (parts.length == 2) {
                return jdbcTemplate.queryForList(
                        "select distinct u.id from b_user u join b_user_profile_tag t on t.user_id=u.id " +
                                "where u.role='1' and t.tag_type=? and t.tag_value=?",
                        Long.class, parts[0], parts[1]);
            }
            return jdbcTemplate.queryForList(
                    "select distinct u.id from b_user u join b_user_profile_tag t on t.user_id=u.id " +
                            "where u.role='1' and t.tag_value=?",
                    Long.class, value);
        }
        return new ArrayList<>();
    }

    private int urgencyRank(String urgency) {
        if ("URGENT".equals(urgency)) return 0;
        if ("HIGH".equals(urgency)) return 1;
        if ("MEDIUM".equals(urgency)) return 2;
        return 3;
    }

    @Scheduled(cron = "0 10 0 * * ?")
    public void generateYesterdayReport() {
        String date = java.time.LocalDate.now().minusDays(1).toString();
        generateBusinessReport(date);
    }

    private Map<String, Object> generateBusinessReport(String date) {
        String reportDate = date == null || !date.matches("\\d{4}-\\d{2}-\\d{2}")
                ? java.time.LocalDate.now().toString() : date;
        Long orderCount = jdbcTemplate.queryForObject(
                "select count(*) from b_order where date(from_unixtime(cast(order_time as unsigned)/1000))=?",
                Long.class, reportDate);
        Long paidCount = jdbcTemplate.queryForObject(
                "select count(*) from b_order where status in ('2','3','4','5','6') " +
                        "and date(from_unixtime(cast(order_time as unsigned)/1000))=?",
                Long.class, reportDate);
        Map<String, Object> sums = jdbcTemplate.queryForMap(
                "select coalesce(sum(cast(price as decimal(12,2))),0) sales," +
                        "coalesce(sum(cost_amount),0) cost,coalesce(sum(gross_profit),0) gross " +
                        "from b_order where status in ('2','3','4','5','6') " +
                        "and date(from_unixtime(cast(order_time as unsigned)/1000))=?",
                reportDate);
        Long newUsers = jdbcTemplate.queryForObject(
                "select count(*) from b_user where role='1' " +
                        "and date(from_unixtime(cast(create_time as unsigned)/1000))=?",
                Long.class, reportDate);
        Long repeatBuyers = jdbcTemplate.queryForObject(
                "select count(*) from (select user_id from b_order where status in ('2','3','4','5','6') " +
                        "group by user_id having count(*)>=2) t",
                Long.class);
        Map<String, Object> ctr = jdbcTemplate.queryForMap(
                "select count(*) exposures,sum(case when f.event_type='CLICK' then 1 else 0 end) clicks " +
                        "from b_recommend_exposure e left join b_recommend_feedback f " +
                        "on f.request_id=e.request_id and f.thing_id=e.thing_id " +
                        "where date(e.create_time)=?", reportDate);
        long exposures = number(ctr.get("exposures"));
        long clicks = number(ctr.get("clicks"));
        java.math.BigDecimal sales = decimal(sums.get("sales"));
        java.math.BigDecimal gross = decimal(sums.get("gross"));
        jdbcTemplate.update(
                "insert into b_business_report(report_date,order_count,paid_order_count,sales_amount," +
                        "cost_amount,gross_profit,gross_margin,new_user_count,repeat_buyer_count," +
                        "recommendation_ctr,create_time) values(?,?,?,?,?,?,?,?,?,?,now()) " +
                        "on duplicate key update order_count=values(order_count)," +
                        "paid_order_count=values(paid_order_count),sales_amount=values(sales_amount)," +
                        "cost_amount=values(cost_amount),gross_profit=values(gross_profit)," +
                        "gross_margin=values(gross_margin),new_user_count=values(new_user_count)," +
                        "repeat_buyer_count=values(repeat_buyer_count),recommendation_ctr=values(recommendation_ctr)",
                reportDate, orderCount, paidCount, sales, decimal(sums.get("cost")), gross,
                divide(gross.multiply(java.math.BigDecimal.valueOf(100)), sales),
                newUsers, repeatBuyers, rate(clicks, exposures));
        return jdbcTemplate.queryForMap("select * from b_business_report where report_date=?", reportDate);
    }

    private List<Map<String, Object>> channelMetrics() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select coalesce(nullif(channel_code,''),'DIRECT') as channel_code," +
                        "count(*) as order_count,count(distinct user_id) as user_count," +
                        "coalesce(sum(cast(price as decimal(12,2))),0) as sales_amount " +
                        "from b_order where status in ('2','3','4','5','6') " +
                        "group by channel_code order by sales_amount desc");
        for (Map<String, Object> row : rows) {
            row.put("averageOrderValue", divide(decimal(row.get("sales_amount")), decimal(row.get("order_count"))));
        }
        return rows;
    }

    private Map<String, Object> funnel() {
        long views = count("select count(*) from b_user_behavior_event where event_type='view'");
        long carts = count("select count(*) from b_user_behavior_event where event_type='cart_add'");
        long orders = count("select count(*) from b_user_behavior_event where event_type='order_create'");
        long paid = count("select count(*) from b_user_behavior_event where event_type='pay'");
        long allOrders = count("select count(*) from b_order");
        long allPaid = count("select count(*) from b_order where status in ('2','3','4','5','6')");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("views", views);
        result.put("cartAdds", carts);
        result.put("orders", orders);
        result.put("paidOrders", paid);
        result.put("historicalOrders", allOrders);
        result.put("historicalPaidOrders", allPaid);
        result.put("viewToCartRate", cappedRate(carts, views));
        result.put("viewToOrderRate", cappedRate(orders, views));
        result.put("viewToPaidRate", cappedRate(paid, views));
        result.put("historicalPaymentRate", rate(allPaid, allOrders));
        return result;
    }

    private Map<String, Object> inventory() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select id,title,repertory,sales_count,price,cost_price," +
                        "cast(coalesce(nullif(repertory,''),'0') as unsigned) as stock," +
                        "greatest(0, cast(ceiling(coalesce(sales_count,0) * 0.2) as signed) - " +
                        "cast(coalesce(nullif(repertory,''),'0') as unsigned)) as suggested_restock " +
                        "from b_thing where status='0' and cast(coalesce(nullif(repertory,''),'0') as unsigned) <= 20 " +
                        "order by stock asc, sales_count desc limit 50");
        Double retailValue = jdbcTemplate.queryForObject(
                "select coalesce(sum(cast(coalesce(nullif(repertory,''),'0') as unsigned) * " +
                        "cast(coalesce(nullif(price,''),'0') as decimal(10,2))),0) from b_thing",
                Double.class);
        Double costValue = jdbcTemplate.queryForObject(
                "select coalesce(sum(cast(coalesce(nullif(repertory,''),'0') as unsigned) * cost_price),0) " +
                        "from b_thing where cost_price is not null",
                Double.class);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("lowStockCount", rows.size());
        result.put("lowStockItems", rows);
        result.put("inventoryRetailValue", round(retailValue));
        result.put("knownCostValue", round(costValue));
        return result;
    }

    private List<Map<String, Object>> recommendationMetrics() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select e.strategy,count(*) as exposures," +
                        "sum(case when f.event_type='CLICK' then 1 else 0 end) as clicks," +
                        "sum(case when f.event_type='PURCHASE' then 1 else 0 end) as purchases " +
                        "from b_recommend_exposure e " +
                        "left join b_recommend_feedback f on f.request_id=e.request_id and f.thing_id=e.thing_id " +
                        "group by e.strategy order by exposures desc");
        for (Map<String, Object> row : rows) {
            long exposures = number(row.get("exposures"));
            long clicks = number(row.get("clicks"));
            long purchases = number(row.get("purchases"));
            row.put("ctr", rate(clicks, exposures));
            row.put("cvr", rate(purchases, clicks));
            row.put("purchaseRate", rate(purchases, exposures));
        }
        return rows;
    }

    private Map<String, Object> operations() {
        long pendingShipment = count("select count(*) from b_order where status in ('2','3')");
        long pendingAfterSale = count("select count(*) from b_after_sale where status='PENDING'");
        long overdueAfterSale = count(
                "select count(*) from b_after_sale where status='PENDING' " +
                        "and create_time < date_sub(now(), interval 24 hour)");
        Double averageAfterSaleHours = jdbcTemplate.queryForObject(
                "select coalesce(avg(timestampdiff(hour,create_time,coalesce(update_time,now()))),0) " +
                        "from b_after_sale where status <> 'PENDING'",
                Double.class);
        long pendingPhysicalActions = count(
                "select count(*) from b_device_action where status in ('PENDING','SENT')");
        long offlineDevices = count(
                "select count(*) from b_device where status <> 'ONLINE' or last_seen_time is null " +
                        "or last_seen_time < date_sub(now(), interval 5 minute)");
        long pendingLogistics = count(
                "select count(*) from b_order where status='4' and tracking_no is null");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("pendingShipment", pendingShipment);
        result.put("pendingAfterSale", pendingAfterSale);
        result.put("overdueAfterSale", overdueAfterSale);
        result.put("averageAfterSaleHours", averageAfterSaleHours == null
                ? 0 : Math.round(averageAfterSaleHours * 10.0) / 10.0);
        result.put("pendingPhysicalActions", pendingPhysicalActions);
        result.put("offlineDevices", offlineDevices);
        result.put("pendingLogistics", pendingLogistics);
        return result;
    }

    private long count(String sql) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class);
        return value == null ? 0 : value;
    }

    private String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private Long longValue(Object value) {
        try {
            return value == null ? null : Long.parseLong(String.valueOf(value));
        } catch (Exception e) {
            return null;
        }
    }

    private Integer intValue(Object value) {
        try {
            return value == null ? null : Integer.parseInt(String.valueOf(value));
        } catch (Exception e) {
            return null;
        }
    }

    private Long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (Exception e) {
            return null;
        }
    }

    private long number(Object value) {
        if (value == null) return 0;
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (Exception e) {
            return 0;
        }
    }

    private double rate(long numerator, long denominator) {
        return denominator <= 0 ? 0 : Math.round(numerator * 10000.0 / denominator) / 100.0;
    }

    private double cappedRate(long numerator, long denominator) {
        return Math.min(100.0, rate(numerator, denominator));
    }

    private double round(Double value) {
        return value == null ? 0 : Math.round(value * 100.0) / 100.0;
    }

    private java.math.BigDecimal decimal(Object value) {
        if (value == null) return java.math.BigDecimal.ZERO;
        try {
            return new java.math.BigDecimal(String.valueOf(value));
        } catch (Exception e) {
            return java.math.BigDecimal.ZERO;
        }
    }

    private java.math.BigDecimal divide(java.math.BigDecimal numerator, java.math.BigDecimal denominator) {
        if (denominator == null || denominator.compareTo(java.math.BigDecimal.ZERO) == 0) {
            return java.math.BigDecimal.ZERO;
        }
        return numerator.divide(denominator, 2, java.math.RoundingMode.HALF_UP);
    }
}
