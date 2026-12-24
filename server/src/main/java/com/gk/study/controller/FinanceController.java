package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.permission.DataScope;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.utils.DataScopeUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/finance")
public class FinanceController {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/summary")
    public APIResponse summary(@RequestParam(defaultValue = "30") Integer days,
                               HttpServletRequest request) {
        int window = Math.max(1, Math.min(days == null ? 30 : days, 365));
        String dateFrom = String.valueOf(System.currentTimeMillis() - window * 86_400_000L);
        String scope = orderScope(request, "o");
        Map<String, Object> summary = jdbcTemplate.queryForMap(
                "select count(*) as order_count," +
                        "coalesce(sum(cast(o.price as decimal(12,2))),0) as sales_amount," +
                        "coalesce(sum(o.cost_amount),0) as cost_amount," +
                        "coalesce(sum(o.gross_profit),0) as gross_profit " +
                        "from b_order o where o.status in ('2','3','4','5','6') " +
                        "and o.order_time >= ?" + scope,
                dateFrom);
        BigDecimal sales = decimal(summary.get("sales_amount"));
        BigDecimal gross = decimal(summary.get("gross_profit"));
        summary.put("grossMargin", rate(gross, sales));
        summary.put("averageOrderValue", divide(sales, decimal(summary.get("order_count"))));
        summary.put("refundAmount", jdbcTemplate.queryForObject(
                "select coalesce(sum(cast(price as decimal(12,2))),0) from b_order " +
                        "where status='9' and order_time >= ?",
                BigDecimal.class,
                dateFrom));
        summary.put("pendingSettlementCount", jdbcTemplate.queryForObject(
                "select count(*) from b_order where status='6' and settlement_status='PENDING'",
                Long.class));
        summary.put("daily", jdbcTemplate.queryForList(
                "select date_format(from_unixtime(cast(o.order_time as unsigned)/1000),'%Y-%m-%d') as day," +
                        "count(*) as order_count," +
                        "coalesce(sum(cast(o.price as decimal(12,2))),0) as sales_amount," +
                        "coalesce(sum(o.gross_profit),0) as gross_profit " +
                        "from b_order o where o.status in ('2','3','4','5','6') " +
                        "and o.order_time >= ?" + scope + " group by day order by day",
                dateFrom));
        summary.put("channels", jdbcTemplate.queryForList(
                "select coalesce(nullif(o.channel_code,''),'DIRECT') as channel_code," +
                        "count(*) as order_count,coalesce(sum(cast(o.price as decimal(12,2))),0) as sales_amount " +
                        "from b_order o where o.status in ('2','3','4','5','6') and o.order_time >= ?" + scope + " " +
                        "group by channel_code order by sales_amount desc",
                dateFrom));
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", summary);
    }

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/reconciliation")
    public APIResponse reconciliation(HttpServletRequest request) {
        String scope = orderScope(request, "o");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("paidWithoutPayment", jdbcTemplate.queryForList(
                "select o.id,o.order_number,o.price,o.status from b_order o " +
                        "where o.status in ('2','3','4','5','6') and not exists (" +
                        "select 1 from b_payment_record p where p.order_id=o.id and p.status='PAID')" + scope + " " +
                        "order by o.id desc limit 100"));
        result.put("paymentWithoutPaidOrder", jdbcTemplate.queryForList(
                "select p.id,p.payment_no,p.order_number,p.amount,p.status,o.status as order_status " +
                        "from b_payment_record p join b_order o on o.id=p.order_id " +
                        "where p.status='PAID' and o.status not in ('2','3','4','5','6')" + scope + " " +
                        "order by p.id desc limit 100"));
        result.put("amountMismatch", jdbcTemplate.queryForList(
                "select p.payment_no,p.order_number,p.amount as payment_amount," +
                        "cast(o.price as decimal(12,2)) as order_amount " +
                        "from b_payment_record p join b_order o on o.id=p.order_id " +
                        "where p.status='PAID' and p.amount <> cast(o.price as decimal(12,2))" + scope + " " +
                        "order by p.id desc limit 100"));
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", result);
    }

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/settle")
    public APIResponse settle(HttpServletRequest request) {
        String scope = orderScope(request, "");
        List<Map<String, Object>> orders = jdbcTemplate.queryForList(
                "select id,order_number,cast(price as decimal(12,2)) as price,cost_amount," +
                        "gross_profit,gross_margin,channel_code " +
                        "from b_order where status='6' and settlement_status='PENDING'" + scope + " " +
                        "order by id limit 1000");
        if (orders.isEmpty()) {
            return new APIResponse(ResponeCode.FAIL, "没有待结算订单");
        }
        BigDecimal sales = BigDecimal.ZERO;
        BigDecimal cost = BigDecimal.ZERO;
        BigDecimal gross = BigDecimal.ZERO;
        for (Map<String, Object> order : orders) {
            sales = sales.add(decimal(order.get("price")));
            cost = cost.add(decimal(order.get("cost_amount")));
            gross = gross.add(decimal(order.get("gross_profit")));
        }
        String settlementNo = "SET" + new SimpleDateFormat("yyyyMMddHHmmss")
                .format(new Date()) + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        jdbcTemplate.update(
                "insert into b_finance_settlement(settlement_no,order_count,sales_amount,cost_amount," +
                        "gross_profit,gross_margin,status,operator_id,create_time) values(?,?,?,?,?,?,?,?,now())",
                settlementNo, orders.size(), sales, cost, gross, rate(gross, sales), "SETTLED",
                parseLong(DataScopeUtils.getOperatorId(request)));
        Long settlementId = jdbcTemplate.queryForObject(
                "select id from b_finance_settlement where settlement_no=?",
                Long.class, settlementNo);
        for (Map<String, Object> order : orders) {
            jdbcTemplate.update(
                    "insert into b_finance_settlement_item(settlement_id,order_id,order_number," +
                            "sales_amount,cost_amount,gross_profit,gross_margin) values(?,?,?,?,?,?,?)",
                    settlementId,
                    order.get("id"),
                    order.get("order_number"),
                    decimal(order.get("price")),
                    decimal(order.get("cost_amount")),
                    decimal(order.get("gross_profit")),
                    decimal(order.get("gross_margin")));
        }
        jdbcTemplate.update(
                "update b_order set settlement_status='SETTLED',settled_time=now() " +
                        "where status='6' and settlement_status='PENDING'" + scope + " limit 1000");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("settlementNo", settlementNo);
        result.put("settlementId", settlementId);
        result.put("orderCount", orders.size());
        result.put("salesAmount", sales);
        result.put("costAmount", cost);
        result.put("grossProfit", gross);
        result.put("grossMargin", rate(gross, sales));
        return new APIResponse(ResponeCode.SUCCESS, "结算完成", result);
    }

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/settlements")
    public APIResponse settlements(@RequestParam(defaultValue = "30") Integer limit) {
        int size = Math.max(1, Math.min(limit == null ? 30 : limit, 200));
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", jdbcTemplate.queryForList(
                "select * from b_finance_settlement order by id desc limit " + size));
    }

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/settlements/{id}/items")
    public APIResponse settlementItems(@org.springframework.web.bind.annotation.PathVariable Long id) {
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", jdbcTemplate.queryForList(
                "select i.*,o.channel_code from b_finance_settlement_item i " +
                        "join b_order o on o.id=i.order_id where i.settlement_id=? order by i.id",
                id));
    }

    @Access(level = AccessLevel.ADMIN)
    @GetMapping(value = "/export", produces = "text/csv")
    public ResponseEntity<byte[]> export(@RequestParam(defaultValue = "30") Integer days,
                                         HttpServletRequest request) {
        int window = Math.max(1, Math.min(days == null ? 30 : days, 365));
        String scope = orderScope(request, "o");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select o.order_number,o.order_time,o.price,o.cost_amount,o.gross_profit,o.gross_margin," +
                        "o.channel_code,o.status from b_order o " +
                        "where o.status in ('2','3','4','5','6','9') and o.order_time >= ?" + scope + " " +
                        "order by o.order_time desc limit 5000",
                String.valueOf(System.currentTimeMillis() - window * 86_400_000L));
        StringBuilder csv = new StringBuilder();
        csv.append('\uFEFF');
        csv.append("订单号,下单时间,销售额(元),成本(元),毛利(元),毛利率(%),下单渠道,订单状态\r\n");
        for (Map<String, Object> row : rows) {
            csv.append(csv(row.get("order_number"))).append(',')
                    .append(csv(formatOrderTime(row.get("order_time")))).append(',')
                    .append(csv(row.get("price"))).append(',')
                    .append(csv(row.get("cost_amount"))).append(',')
                    .append(csv(row.get("gross_profit"))).append(',')
                    .append(csv(marginPercent(row.get("gross_margin")))).append(',')
                    .append(csv(channelName(row.get("channel_code")))).append(',')
                    .append(csv(statusName(row.get("status")))).append("\r\n");
        }
        byte[] body = csv.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8));
        headers.set(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=finance-" + new SimpleDateFormat("yyyyMMdd").format(new Date()) + ".csv");
        return new ResponseEntity<>(body, headers, org.springframework.http.HttpStatus.OK);
    }

    private BigDecimal decimal(Object value) {
        if (value == null) return BigDecimal.ZERO;
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }

    private BigDecimal divide(BigDecimal numerator, BigDecimal denominator) {
        if (denominator == null || denominator.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }
        return numerator.divide(denominator, 2, RoundingMode.HALF_UP);
    }

    private BigDecimal rate(BigDecimal numerator, BigDecimal denominator) {
        if (denominator == null || denominator.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }
        return numerator.multiply(BigDecimal.valueOf(100))
                .divide(denominator, 2, RoundingMode.HALF_UP);
    }

    private Long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (Exception e) {
            return null;
        }
    }

    private String orderScope(HttpServletRequest request, String alias) {
        DataScope scope = DataScopeUtils.getScope(request);
        String prefix = alias == null || alias.trim().isEmpty() ? "" : alias.trim() + ".";
        if (scope == DataScope.TODAY) {
            return " and " + prefix + "order_time >= '"
                    + DataScopeUtils.todayStartMillis() + "'";
        }
        if (scope == DataScope.SELF) {
            String operatorId = DataScopeUtils.getOperatorId(request);
            if (operatorId == null || !operatorId.matches("\\d+")) {
                return " and " + prefix + "owner_admin_id = -1";
            }
            return " and " + prefix + "owner_admin_id = " + operatorId;
        }
        return "";
    }

    private String csv(Object value) {
        if (value == null) return "";
        String text = String.valueOf(value);
        if (text.contains(",") || text.contains("\"") || text.contains("\n")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    /** 订单时间是毫秒时间戳，导出时转成看得懂的日期。 */
    private String formatOrderTime(Object value) {
        if (value == null) return "";
        try {
            long millis = Long.parseLong(String.valueOf(value));
            return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date(millis));
        } catch (Exception e) {
            return String.valueOf(value);
        }
    }

    /** 数据库存的是 0-1 的小数，导出成百分数。 */
    private String marginPercent(Object value) {
        BigDecimal margin = decimal(value);
        return margin.multiply(BigDecimal.valueOf(100))
                .setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private String channelName(Object value) {
        String code = value == null ? "" : String.valueOf(value);
        if ("DIRECT".equalsIgnoreCase(code) || code.isEmpty()) return "直接访问";
        if (code.toUpperCase().contains("WECHAT")) return "微信";
        if (code.toUpperCase().contains("ALIPAY")) return "支付宝";
        if (code.toUpperCase().contains("MINI")) return "微信小程序";
        if ("H5".equalsIgnoreCase(code)) return "手机网页";
        if ("APP".equalsIgnoreCase(code)) return "手机应用";
        return code;
    }

    private String statusName(Object value) {
        String status = value == null ? "" : String.valueOf(value);
        switch (status) {
            case "1": return "待付款";
            case "2": return "已付款";
            case "3": return "待发货";
            case "4": return "已发货";
            case "5": return "已收货";
            case "6": return "已完成";
            case "7": return "已取消";
            case "8": return "退款中";
            case "9": return "已退款";
            default: return status.isEmpty() ? "" : "状态" + status;
        }
    }
}
