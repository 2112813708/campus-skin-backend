package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.utils.DataScopeUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/supply")
public class SupplyChainController {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/warehouses")
    public APIResponse warehouses() {
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", jdbcTemplate.queryForList(
                "select w.*,(select count(*) from b_stock_batch b " +
                        "where b.warehouse_id=w.id and b.remaining_quantity>0 and b.status='AVAILABLE') as batch_count," +
                        "(select coalesce(sum(b.remaining_quantity),0) from b_stock_batch b " +
                        "where b.warehouse_id=w.id and b.status='AVAILABLE') as stock_quantity " +
                        "from b_warehouse w order by w.status desc,w.id desc"));
    }

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/warehouse/save")
    public APIResponse saveWarehouse(@RequestBody Map<String, Object> body) {
        Long id = longValue(body.get("id"));
        String code = text(body.get("code"));
        String name = text(body.get("name"));
        if (code == null || code.trim().isEmpty() || name == null || name.trim().isEmpty()) {
            return new APIResponse(ResponeCode.FAIL, "仓库编码和名称不能为空");
        }
        code = code.trim().toUpperCase();
        Long duplicate = queryLong(
                "select count(*) from b_warehouse where code=? and (? is null or id<>?)",
                code, id, id);
        if (duplicate != null && duplicate > 0) {
            return new APIResponse(ResponeCode.FAIL, "仓库编码已存在");
        }
        if (id == null) {
            jdbcTemplate.update(
                    "insert into b_warehouse(code,name,location,status,create_time) values(?,?,?,1,now())",
                    code, name.trim(), text(body.get("location")));
        } else {
            jdbcTemplate.update(
                    "update b_warehouse set code=?,name=?,location=? where id=?",
                    code, name.trim(), text(body.get("location")), id);
        }
        return new APIResponse(ResponeCode.SUCCESS, "保存成功");
    }

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/warehouse/status")
    public APIResponse warehouseStatus(@RequestParam Long id, @RequestParam Integer status) {
        if (id == null) {
            return new APIResponse(ResponeCode.FAIL, "仓库不能为空");
        }
        jdbcTemplate.update("update b_warehouse set status=? where id=?",
                status != null && status == 1 ? 1 : 0, id);
        return new APIResponse(ResponeCode.SUCCESS, "状态已更新");
    }

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/suppliers")
    public APIResponse suppliers() {
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", jdbcTemplate.queryForList(
                "select * from b_supplier order by status desc,id desc"));
    }

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/supplier/save")
    public APIResponse saveSupplier(@RequestBody Map<String, Object> body) {
        Long id = longValue(body.get("id"));
        String name = text(body.get("name"));
        if (name == null || name.trim().isEmpty()) {
            return new APIResponse(ResponeCode.FAIL, "供应商名称不能为空");
        }
        if (id == null) {
            jdbcTemplate.update(
                    "insert into b_supplier(name,contact_name,phone,address,status,create_time,update_time) " +
                            "values(?,?,?,?,1,now(),now())",
                    name.trim(), text(body.get("contactName")), text(body.get("phone")), text(body.get("address")));
        } else {
            jdbcTemplate.update(
                    "update b_supplier set name=?,contact_name=?,phone=?,address=?,update_time=now() where id=?",
                    name.trim(), text(body.get("contactName")), text(body.get("phone")),
                    text(body.get("address")), id);
        }
        return new APIResponse(ResponeCode.SUCCESS, "保存成功");
    }

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/supplier/status")
    public APIResponse supplierStatus(@RequestParam Long id, @RequestParam Integer status) {
        jdbcTemplate.update("update b_supplier set status=?,update_time=now() where id=?",
                status != null && status == 1 ? 1 : 0, id);
        return new APIResponse(ResponeCode.SUCCESS, "状态已更新");
    }

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/purchases")
    public APIResponse purchases() {
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", jdbcTemplate.queryForList(
                "select p.*,s.name as supplier_name,w.name as warehouse_name," +
                        "u.username as creator_name,au.username as approver_name," +
                        "(select count(*) from b_purchase_order_item i where i.purchase_id=p.id) as item_count " +
                        "from b_purchase_order p left join b_supplier s on s.id=p.supplier_id " +
                        "left join b_warehouse w on w.id=p.warehouse_id " +
                        "left join b_user u on u.id=p.created_by " +
                        "left join b_user au on au.id=p.approver_id " +
                        "order by p.id desc limit 200"));
    }

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/purchase/items")
    public APIResponse purchaseItems(@RequestParam Long id) {
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", jdbcTemplate.queryForList(
                "select i.*,t.title,coalesce(concat(s.spec_name,':',s.spec_value),'默认规格') as sku_name " +
                        "from b_purchase_order_item i join b_thing t on t.id=i.thing_id " +
                        "left join b_thing_sku s on s.id=i.sku_id where i.purchase_id=? order by i.id",
                id));
    }

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/purchase/create")
    @Transactional(rollbackFor = Exception.class)
    public APIResponse createPurchase(@RequestBody Map<String, Object> body,
                                      HttpServletRequest request) {
        Long supplierId = longValue(body.get("supplierId"));
        Object rawItems = body.get("items");
        if (supplierId == null || !(rawItems instanceof List) || ((List<?>) rawItems).isEmpty()) {
            return new APIResponse(ResponeCode.FAIL, "供应商和采购明细不能为空");
        }
        String purchaseNo = "PO" + new SimpleDateFormat("yyyyMMddHHmmss")
                .format(new Date()) + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        BigDecimal total = BigDecimal.ZERO;
        Long warehouseId = defaultLong(body.get("warehouseId"));
        if (warehouseId <= 0) {
            warehouseId = queryLong("select id from b_warehouse where status=1 order by id limit 1");
        }
        if (warehouseId == null) {
            return new APIResponse(ResponeCode.FAIL, "请先启用至少一个仓库");
        }
        Long purchaseId = insertPurchase(purchaseNo, supplierId, warehouseId, text(body.get("remark")),
                parseLong(DataScopeUtils.getOperatorId(request)));
        for (Object raw : (List<?>) rawItems) {
            if (!(raw instanceof Map)) continue;
            Map<?, ?> item = (Map<?, ?>) raw;
            Long thingId = longValue(item.get("thingId"));
            Integer quantity = intValue(item.get("quantity"));
            BigDecimal unitCost = decimal(item.get("unitCost"));
            if (thingId == null || quantity == null || quantity <= 0) continue;
            BigDecimal subtotal = unitCost.multiply(BigDecimal.valueOf(quantity));
            jdbcTemplate.update(
                    "insert into b_purchase_order_item(purchase_id,thing_id,sku_id,quantity,unit_cost,subtotal) " +
                            "values(?,?,?,?,?,?)",
                    purchaseId, thingId, defaultLong(item.get("skuId")), quantity, unitCost, subtotal);
            total = total.add(subtotal);
        }
        jdbcTemplate.update("update b_purchase_order set total_amount=? where id=?", total, purchaseId);
        return new APIResponse(ResponeCode.SUCCESS, "采购单创建成功", purchaseId);
    }

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/purchase/submit")
    public APIResponse submitPurchase(@RequestParam Long id) {
        Map<String, Object> purchase = findPurchase(id);
        if (purchase == null) {
            return new APIResponse(ResponeCode.FAIL, "采购单不存在");
        }
        String status = text(purchase.get("status"));
        if (!"DRAFT".equals(status) && !"REJECTED".equals(status)) {
            return new APIResponse(ResponeCode.FAIL, "当前状态不可提交审批");
        }
        Long itemCount = queryLong(
                "select count(*) from b_purchase_order_item where purchase_id=?", id);
        if (itemCount == null || itemCount == 0) {
            return new APIResponse(ResponeCode.FAIL, "采购单没有明细");
        }
        jdbcTemplate.update(
                "update b_purchase_order set status='PENDING_APPROVAL',approver_id=null," +
                        "approved_time=null,approval_remark=null where id=?", id);
        return new APIResponse(ResponeCode.SUCCESS, "已提交审批");
    }

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/purchase/approve")
    public APIResponse approvePurchase(@RequestParam Long id,
                                       @RequestParam(required = false) String remark,
                                       HttpServletRequest request) {
        Map<String, Object> purchase = findPurchase(id);
        if (purchase == null) {
            return new APIResponse(ResponeCode.FAIL, "采购单不存在");
        }
        if (!"PENDING_APPROVAL".equals(text(purchase.get("status")))) {
            return new APIResponse(ResponeCode.FAIL, "仅待审批采购单可通过审批");
        }
        jdbcTemplate.update(
                "update b_purchase_order set status='APPROVED',approver_id=?," +
                        "approved_time=now(),approval_remark=? where id=?",
                parseLong(DataScopeUtils.getOperatorId(request)),
                remark == null ? "审批通过" : remark, id);
        return new APIResponse(ResponeCode.SUCCESS, "审批通过");
    }

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/purchase/reject")
    public APIResponse rejectPurchase(@RequestParam Long id,
                                      @RequestParam(required = false) String remark,
                                      HttpServletRequest request) {
        Map<String, Object> purchase = findPurchase(id);
        if (purchase == null) {
            return new APIResponse(ResponeCode.FAIL, "采购单不存在");
        }
        if (!"PENDING_APPROVAL".equals(text(purchase.get("status")))) {
            return new APIResponse(ResponeCode.FAIL, "仅待审批采购单可驳回");
        }
        jdbcTemplate.update(
                "update b_purchase_order set status='REJECTED',approver_id=?," +
                        "approved_time=now(),approval_remark=? where id=?",
                parseLong(DataScopeUtils.getOperatorId(request)),
                remark == null || remark.trim().isEmpty() ? "审批驳回" : remark, id);
        return new APIResponse(ResponeCode.SUCCESS, "已驳回");
    }

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/purchase/receive")
    @Transactional(rollbackFor = Exception.class)
    public APIResponse receivePurchase(@RequestParam Long id) {
        List<Map<String, Object>> purchaseRows = jdbcTemplate.queryForList(
                "select * from b_purchase_order where id=? limit 1", id);
        if (purchaseRows.isEmpty()) {
            return new APIResponse(ResponeCode.FAIL, "采购单不存在");
        }
        Map<String, Object> purchase = purchaseRows.get(0);
        if ("RECEIVED".equals(purchase.get("status"))) {
            return new APIResponse(ResponeCode.FAIL, "采购单已收货");
        }
        if (!"APPROVED".equals(text(purchase.get("status")))) {
            return new APIResponse(ResponeCode.FAIL, "采购单审批通过后才能收货入库");
        }
        Long warehouseId = longValue(purchase.get("warehouse_id"));
        if (warehouseId == null) {
            warehouseId = 1L;
        }
        List<Map<String, Object>> items = jdbcTemplate.queryForList(
                "select * from b_purchase_order_item where purchase_id=? order by id", id);
        for (Map<String, Object> item : items) {
            Long thingId = longValue(item.get("thing_id"));
            Long skuId = defaultLong(item.get("sku_id"));
            int quantity = intValue(item.get("quantity"));
            BigDecimal unitCost = decimal(item.get("unit_cost"));
            String batchNo = String.valueOf(purchase.get("purchase_no")) + "-" + item.get("id");
            jdbcTemplate.update(
                    "insert into b_stock_batch(thing_id,sku_id,warehouse_id,supplier_id,purchase_id,batch_no," +
                            "quantity,remaining_quantity,unit_cost,status,create_time) " +
                            "values(?,?,?,?,?,?,?,?,?,?,now())",
                    thingId, skuId, warehouseId, purchase.get("supplier_id"), id, batchNo,
                    quantity, quantity, unitCost, "AVAILABLE");
            jdbcTemplate.update(
                    "update b_thing set repertory=cast(cast(coalesce(nullif(repertory,''),'0') as unsigned)+? as char)," +
                            "cost_price=? where id=?",
                    quantity, unitCost, thingId);
            if (skuId != null && skuId > 0) {
                jdbcTemplate.update("update b_thing_sku set stock=stock+? where id=?", quantity, skuId);
            }
        }
        jdbcTemplate.update(
                "update b_purchase_order set status='RECEIVED',received_time=now() where id=?", id);
        return new APIResponse(ResponeCode.SUCCESS, "收货入库成功");
    }

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/batches")
    public APIResponse batches(@RequestParam(required = false) Integer expiryDays) {
        String where = expiryDays == null
                ? ""
                : " where expiry_date is not null and expiry_date <= date_add(curdate(), interval "
                + Math.max(1, Math.min(expiryDays, 365)) + " day)";
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", jdbcTemplate.queryForList(
                "select b.*,t.title,s.name as supplier_name,w.name as warehouse_name," +
                        "datediff(expiry_date,curdate()) as days_to_expiry " +
                        "from b_stock_batch b join b_thing t on t.id=b.thing_id " +
                        "left join b_supplier s on s.id=b.supplier_id " +
                        "left join b_warehouse w on w.id=b.warehouse_id" + where +
                        " order by expiry_date is null,expiry_date asc,id desc limit 300"));
    }

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/outbounds")
    public APIResponse outbounds() {
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", jdbcTemplate.queryForList(
                "select o.*,w.name as warehouse_name,u.username as operator_name," +
                        "(select count(*) from b_stock_outbound_item i where i.outbound_id=o.id) as item_count," +
                        "(select coalesce(sum(i.quantity),0) from b_stock_outbound_item i " +
                        "where i.outbound_id=o.id) as total_quantity," +
                        "(select coalesce(sum(i.quantity*i.unit_cost),0) from b_stock_outbound_item i " +
                        "where i.outbound_id=o.id) as total_cost " +
                        "from b_stock_outbound o left join b_warehouse w on w.id=o.warehouse_id " +
                        "left join b_user u on u.id=o.operator_id order by o.id desc limit 200"));
    }

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/outbound/items")
    public APIResponse outboundItems(@RequestParam Long id) {
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", jdbcTemplate.queryForList(
                "select i.*,t.title,coalesce(nullif(concat(s.spec_name,':',s.spec_value),':'),'默认规格') as sku_name " +
                        "from b_stock_outbound_item i join b_thing t on t.id=i.thing_id " +
                        "left join b_thing_sku s on s.id=i.sku_id where i.outbound_id=? order by i.id",
                id));
    }

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/outbound/create")
    @Transactional(rollbackFor = Exception.class)
    public APIResponse createOutbound(@RequestBody Map<String, Object> body,
                                      HttpServletRequest request) {
        Long warehouseId = longValue(body.get("warehouseId"));
        Object rawItems = body.get("items");
        if (warehouseId == null || !(rawItems instanceof List) || ((List<?>) rawItems).isEmpty()) {
            return new APIResponse(ResponeCode.FAIL, "仓库和出库明细不能为空");
        }
        Long warehouseEnabled = queryLong(
                "select count(*) from b_warehouse where id=? and status=1", warehouseId);
        if (warehouseEnabled == null || warehouseEnabled == 0) {
            return new APIResponse(ResponeCode.FAIL, "仓库不存在或已停用");
        }

        List<Map<String, Object>> plans = new ArrayList<>();
        BigDecimal totalCost = BigDecimal.ZERO;
        for (Object raw : (List<?>) rawItems) {
            if (!(raw instanceof Map)) continue;
            Map<?, ?> item = (Map<?, ?>) raw;
            Long thingId = longValue(item.get("thingId"));
            Long skuId = defaultLong(item.get("skuId"));
            Integer quantity = intValue(item.get("quantity"));
            if (thingId == null || quantity == null || quantity <= 0) continue;

            List<Map<String, Object>> batches = jdbcTemplate.queryForList(
                    "select id,remaining_quantity,unit_cost from b_stock_batch " +
                            "where warehouse_id=? and thing_id=? and (?=0 or sku_id=?) " +
                            "and status='AVAILABLE' and remaining_quantity>0 " +
                            "order by case when expiry_date is null then 1 else 0 end,expiry_date,id for update",
                    warehouseId, thingId, skuId, skuId);
            int available = 0;
            for (Map<String, Object> batch : batches) {
                available += number(batch.get("remaining_quantity"));
            }
            if (available < quantity) {
                throw new IllegalArgumentException("商品ID " + thingId + " 在所选仓库库存不足，可用 " + available);
            }

            int remaining = quantity;
            BigDecimal itemCost = BigDecimal.ZERO;
            List<Map<String, Object>> allocations = new ArrayList<>();
            for (Map<String, Object> batch : batches) {
                if (remaining <= 0) break;
                int batchRemaining = number(batch.get("remaining_quantity"));
                int used = Math.min(remaining, batchRemaining);
                BigDecimal unitCost = decimal(batch.get("unit_cost"));
                Map<String, Object> allocation = new LinkedHashMap<>();
                allocation.put("batchId", longValue(batch.get("id")));
                allocation.put("used", used);
                allocation.put("unitCost", unitCost);
                allocations.add(allocation);
                itemCost = itemCost.add(unitCost.multiply(BigDecimal.valueOf(used)));
                remaining -= used;
            }
            Map<String, Object> plan = new LinkedHashMap<>();
            plan.put("thingId", thingId);
            plan.put("skuId", skuId);
            plan.put("quantity", quantity);
            plan.put("unitCost", itemCost.divide(BigDecimal.valueOf(quantity), 2,
                    java.math.RoundingMode.HALF_UP));
            plan.put("allocations", allocations);
            plans.add(plan);
            totalCost = totalCost.add(itemCost);
        }
        if (plans.isEmpty()) {
            return new APIResponse(ResponeCode.FAIL, "没有有效出库明细");
        }

        String outboundNo = "OB" + new SimpleDateFormat("yyyyMMddHHmmss")
                .format(new Date()) + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        jdbcTemplate.update(
                "insert into b_stock_outbound(outbound_no,warehouse_id,reason,status,operator_id,create_time) " +
                        "values(?,?,?,'COMPLETED',?,now())",
                outboundNo, warehouseId, text(body.get("reason")),
                parseLong(DataScopeUtils.getOperatorId(request)));
        Long outboundId = queryLong("select id from b_stock_outbound where outbound_no=?", outboundNo);

        for (Map<String, Object> plan : plans) {
            Long thingId = longValue(plan.get("thingId"));
            Long skuId = defaultLong(plan.get("skuId"));
            int quantity = number(plan.get("quantity"));
            jdbcTemplate.update(
                    "insert into b_stock_outbound_item(outbound_id,thing_id,sku_id,quantity,unit_cost) " +
                            "values(?,?,?,?,?)",
                    outboundId, thingId, skuId, quantity, decimal(plan.get("unitCost")));
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> allocations = (List<Map<String, Object>>) plan.get("allocations");
            for (Map<String, Object> allocation : allocations) {
                jdbcTemplate.update(
                        "update b_stock_batch set remaining_quantity=remaining_quantity-?," +
                                "status=case when remaining_quantity-?<=0 then 'DEPLETED' else status end " +
                                "where id=? and remaining_quantity>=?",
                        number(allocation.get("used")), number(allocation.get("used")),
                        longValue(allocation.get("batchId")), number(allocation.get("used")));
            }
            jdbcTemplate.update(
                    "update b_thing set repertory=cast(greatest(0," +
                            "cast(coalesce(nullif(repertory,''),'0') as signed)-?) as char) where id=?",
                    quantity, thingId);
            if (skuId != null && skuId > 0) {
                jdbcTemplate.update(
                        "update b_thing_sku set stock=greatest(0,stock-?) where id=?", quantity, skuId);
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", outboundId);
        result.put("outboundNo", outboundNo);
        result.put("totalCost", totalCost);
        return new APIResponse(ResponeCode.SUCCESS, "出库成功", result);
    }

    private Map<String, Object> findPurchase(Long id) {
        if (id == null) return null;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select * from b_purchase_order where id=? limit 1", id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private Long insertPurchase(String purchaseNo, Long supplierId, Long warehouseId,
                                String remark, Long operatorId) {
        jdbcTemplate.update(
                "insert into b_purchase_order(purchase_no,supplier_id,warehouse_id,status,total_amount," +
                        "remark,created_by,create_time) values(?,?,?,?,?,?,?,now())",
                purchaseNo, supplierId, warehouseId, "DRAFT", BigDecimal.ZERO, remark, operatorId);
        return queryLong("select id from b_purchase_order where purchase_no=?", purchaseNo);
    }

    private Long queryLong(String sql, Object... args) {
        List<Long> rows = jdbcTemplate.queryForList(sql, Long.class, args);
        return rows.isEmpty() ? null : rows.get(0);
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

    private Long defaultLong(Object value) {
        Long result = longValue(value);
        return result == null ? 0L : result;
    }

    private Integer intValue(Object value) {
        try {
            return value == null ? null : Integer.parseInt(String.valueOf(value));
        } catch (Exception e) {
            return null;
        }
    }

    private BigDecimal decimal(Object value) {
        try {
            return value == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(value));
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }

    private int number(Object value) {
        if (value == null) return 0;
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (Exception e) {
            return 0;
        }
    }

    private Long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (Exception e) {
            return null;
        }
    }
}
