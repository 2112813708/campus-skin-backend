package com.gk.study.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.gk.study.entity.Coupon;
import com.gk.study.entity.Order;
import com.gk.study.entity.Promotion;
import com.gk.study.entity.Thing;
import com.gk.study.entity.ThingSku;
import com.gk.study.entity.UserCoupon;
import com.gk.study.mapper.CouponMapper;
import com.gk.study.mapper.OrderMapper;
import com.gk.study.mapper.PromotionMapper;
import com.gk.study.mapper.ThingMapper;
import com.gk.study.mapper.ThingSkuMapper;
import com.gk.study.mapper.UserCouponMapper;
import com.gk.study.service.OrderService;
import com.gk.study.service.CacheService;
import com.gk.study.service.OrderEventPublisher;
import com.gk.study.service.OrderEventService;
import com.gk.study.service.RecommendationService;
import com.gk.study.utils.MemberLevelUtils;
import com.gk.study.utils.DataScopeUtils;
import com.gk.study.permission.DataScope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class OrderServiceImpl extends ServiceImpl<OrderMapper, Order> implements OrderService {

    private static final Logger logger = LoggerFactory.getLogger(OrderServiceImpl.class);

    @Autowired
    OrderMapper mapper;

    @Autowired
    ThingMapper thingMapper;

    @Autowired
    ThingSkuMapper thingSkuMapper;

    @Autowired
    PromotionMapper promotionMapper;

    @Autowired
    UserCouponMapper userCouponMapper;

    @Autowired
    CouponMapper couponMapper;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    CacheService cacheService;

    @Autowired
    OrderEventPublisher orderEventPublisher;

    @Autowired
    OrderEventService orderEventService;

    @Autowired
    RecommendationService recommendationService;

    @Value("${order.payment-timeout-minutes:30}")
    private int paymentTimeoutMinutes;

    @Override
    public List<Order> getOrderList(String dataScope, String operatorId) {
        DataScope scope = DataScope.from(dataScope);
        String todayStart = scope == DataScope.TODAY ? DataScopeUtils.todayStartMillis() : null;
        String ownerId = scope == DataScope.SELF ? operatorId : null;
        return mapper.getList(scope.name(), todayStart, ownerId);
    }

    @Override
    public void createOrder(Order order) {
        long ct = System.currentTimeMillis();
        order.setOrderTime(String.valueOf(ct));
        order.setStatus("1");
        mapper.insert(order);
    }

    @Override
    public void payOrder(Order order) {
        Order dbOrder = getOrderByOrderNumber(order.getOrderNumber());
        if (dbOrder == null) {
            throw new RuntimeException("订单不存在");
        }
        markOrderPaid(dbOrder.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markOrderPaid(Long orderId) {
        Order order = mapper.selectById(orderId);
        if (order == null) {
            throw new RuntimeException("订单不存在");
        }
        if ("2".equals(order.getStatus())) {
            return;
        }
        if (!"1".equals(order.getStatus())) {
            throw new RuntimeException("该订单当前不可支付");
        }
        UpdateWrapper<Order> updateWrapper = new UpdateWrapper<>();
        updateWrapper.eq("id", orderId)
                .eq("status", "1")
                .set("status", "2")
                .set("pay_time", String.valueOf(System.currentTimeMillis()));
        if (mapper.update(null, updateWrapper) == 0) {
            throw new RuntimeException("支付状态已变化，请刷新订单");
        }
        Order paidOrder = mapper.selectById(orderId);
        if (paidOrder != null) {
            if (paidOrder.getRecommendRequestId() != null
                    && paidOrder.getThingId() != null) {
                recommendationService.feedback(
                        paidOrder.getRecommendRequestId(),
                        Long.parseLong(paidOrder.getThingId()),
                        "purchase",
                        parseAmount(paidOrder.getPrice()));
            }
            if (!orderEventPublisher.publishPaid(paidOrder)) {
                orderEventService.handlePaid(paidOrder.getId());
            }
            cacheService.evict("member:info:" + paidOrder.getUserId());
        }
    }

    @Override
    public void deleteOrder(String id) {
        mapper.deleteById(id);
    }

    @Override
    public void updateOrder(Order order) {
        mapper.updateById(order);
    }

    @Override
    public List<Order> getUserOrderList(String userId, String status) {
        return mapper.getUserOrderList(userId, status);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createOrderAndGetId(Order order, Long userCouponId) {
        Order existingOrder = findByIdempotencyKey(order.getUserId(), order.getIdempotencyKey());
        if (existingOrder != null) {
            order.setPrice(existingOrder.getPrice());
            return existingOrder.getId();
        }
        long ct = System.currentTimeMillis();
        order.setOrderTime(String.valueOf(ct));
        order.setStatus("1");
        ThingSku sku = getOrderSku(order);
        deductInventory(order.getThingId(), order.getCount(), order.getSkuId());
        cacheService.evict("thing:detail:" + order.getThingId());

        Thing thing = thingMapper.selectById(order.getThingId());
        if (thing == null) {
            throw new RuntimeException("商品不存在");
        }
        double basePrice = sku == null ? parseAmount(thing.getPrice()) : parseAmount(sku.getPrice());
        double baseAmount = basePrice * parseCount(order.getCount());
        int memberPoints = getMemberPoints(order.getUserId());
        double memberDiscount = MemberLevelUtils.discountByPoints(memberPoints);
        double discountedAmount = baseAmount * memberDiscount;
        Promotion promotion = findBestPromotion(thing, discountedAmount);
        if (promotion != null) {
            order.setPromotionId(promotion.getId());
        }
        double promotionDiscount = calculatePromotionDiscount(promotion, discountedAmount);
        double couponDiscount = 0;

        if (userCouponId != null) {
            if (promotion != null && promotion.getStackable() != null && promotion.getStackable() == 0) {
                throw new RuntimeException("当前活动不可与优惠券叠加");
            }
            UserCoupon userCoupon = userCouponMapper.selectById(userCouponId);
            if (userCoupon == null
                    || !String.valueOf(userCoupon.getUserId()).equals(order.getUserId())
                    || userCoupon.getStatus() != 1) {
                throw new RuntimeException("优惠券不可用");
            }
            Coupon coupon = couponMapper.selectById(userCoupon.getCouponId());
            if (coupon == null || coupon.getStatus() == null || coupon.getStatus() != 1) {
                throw new RuntimeException("优惠券不存在或已停用");
            }
            if (promotionDiscount > 0 && coupon.getStackable() != null && coupon.getStackable() == 0) {
                throw new RuntimeException("该优惠券不可与当前活动叠加");
            }
            LocalDateTime now = LocalDateTime.now();
            if ((coupon.getStartTime() != null && now.isBefore(coupon.getStartTime()))
                    || (coupon.getEndTime() != null && now.isAfter(coupon.getEndTime()))) {
                throw new RuntimeException("优惠券不在有效期内");
            }
            if (coupon.getThreshold() != null && discountedAmount < coupon.getThreshold().doubleValue()) {
                throw new RuntimeException("未满足优惠券使用门槛");
            }
            if (coupon.getType() != null && coupon.getType() == 1) {
                couponDiscount = coupon.getAmount() == null ? 0 : coupon.getAmount().doubleValue();
            } else if (coupon.getType() != null && coupon.getType() == 2) {
                if (coupon.getDiscount() == null) {
                    throw new RuntimeException("折扣券配置异常");
                }
                couponDiscount = discountedAmount * (1 - coupon.getDiscount().doubleValue());
            }
            couponDiscount = Math.min(couponDiscount, discountedAmount);
        }

        double finalAmount = Math.max(0, discountedAmount - promotionDiscount - couponDiscount);
        order.setPrice(BigDecimal.valueOf(finalAmount).setScale(2, RoundingMode.HALF_UP).toPlainString());
        order.setCouponDiscount(BigDecimal.valueOf(couponDiscount).setScale(2, RoundingMode.HALF_UP).toPlainString());
        order.setPromotionDiscount(BigDecimal.valueOf(promotionDiscount).setScale(2, RoundingMode.HALF_UP).toPlainString());
        BigDecimal costAmount = null;
        if (thing.getCostPrice() != null) {
            costAmount = thing.getCostPrice()
                    .multiply(BigDecimal.valueOf(parseCount(order.getCount())))
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal grossProfit = BigDecimal.valueOf(finalAmount)
                    .subtract(costAmount)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal grossMargin = finalAmount <= 0
                    ? BigDecimal.ZERO
                    : grossProfit.divide(BigDecimal.valueOf(finalAmount), 4, RoundingMode.HALF_UP);
            order.setCostAmount(costAmount);
            order.setGrossProfit(grossProfit);
            order.setGrossMargin(grossMargin);
        }
        order.setSettlementStatus("PENDING");
        try {
            mapper.insert(order);
            orderEventPublisher.publishCreated(order);
        } catch (DuplicateKeyException e) {
            Order duplicatedOrder = findByIdempotencyKey(order.getUserId(), order.getIdempotencyKey());
            if (duplicatedOrder != null) {
                if (order.getThingId() != null) {
                    restoreInventoryForOrder(order);
                    cacheService.evict("thing:detail:" + order.getThingId());
                }
                order.setPrice(duplicatedOrder.getPrice());
                return duplicatedOrder.getId();
            }
            throw e;
        }

        if (userCouponId != null) {
            UserCoupon updateCoupon = new UserCoupon();
            updateCoupon.setId(userCouponId);
            updateCoupon.setStatus(2);
            updateCoupon.setOrderId(order.getId());
            updateCoupon.setUsedTime(LocalDateTime.now());
            updateCoupon.setUpdateTime(LocalDateTime.now());
            userCouponMapper.updateById(updateCoupon);
        }
        return order.getId();
    }

    @Override
    public void restoreInventory(Long orderId) {
        Order order = mapper.selectById(orderId);
        if (order == null || order.getThingId() == null || "7".equals(order.getStatus())) {
            return;
        }
        int count = parseCount(order.getCount());
        if (order.getSkuId() != null) {
            thingSkuMapper.restoreInventory(order.getSkuId(), count);
        }
        thingMapper.restoreInventory(parseThingId(order.getThingId()), count);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void advanceOrder(Long orderId, String targetStatus) {
        Order order = mapper.selectById(orderId);
        if (order == null) {
            throw new RuntimeException("订单不存在");
        }
        String currentStatus = order.getStatus();
        if (targetStatus == null || targetStatus.equals(currentStatus)) {
            return;
        }
        if (!isTransitionAllowed(currentStatus, targetStatus)) {
            throw new RuntimeException("订单状态不允许从" + statusName(currentStatus) + "变更为" + statusName(targetStatus));
        }

        UpdateWrapper<Order> wrapper = new UpdateWrapper<>();
        wrapper.eq("id", orderId).eq("status", currentStatus).set("status", targetStatus);
        if (mapper.update(null, wrapper) == 0) {
            throw new RuntimeException("订单状态已被更新，请刷新后重试");
        }

        if (("7".equals(targetStatus) || "9".equals(targetStatus))
                && order.getThingId() != null) {
            restoreInventoryForOrder(order);
        }
        if ("7".equals(targetStatus)) {
            jdbcTemplate.update(
                    "update b_payment_record set status = 'CLOSED', fail_reason = '订单已取消', update_time = now() " +
                            "where order_id = ? and status = 'CREATED'",
                    orderId
            );
        }
        if ("9".equals(targetStatus)) {
            if (order.getThingId() != null) {
                jdbcTemplate.update(
                        "update b_thing set sales_count = greatest(0, sales_count - ?) where id = ?",
                        parseCount(order.getCount()), parseThingId(order.getThingId())
                );
            }
            int refundPoints = (int) parseAmount(order.getPrice());
            if (refundPoints > 0) {
                jdbcTemplate.update(
                        "insert ignore into b_points_ledger " +
                                "(user_id, amount, source, source_id, remark, expire_time, create_time) " +
                                "values (?, ?, 'REFUND', ?, ?, null, now())",
                        Long.parseLong(order.getUserId()),
                        -refundPoints,
                        String.valueOf(order.getId()),
                        "退款扣回：" + order.getOrderNumber()
                );
            }
        }
        if (!orderEventPublisher.publishStatusChanged(order, targetStatus)) {
            orderEventService.handleStatusChanged(order.getId(), targetStatus);
        }
        cacheService.evict("thing:detail:" + order.getThingId());
    }

    @Override
    @Scheduled(fixedDelay = 60000L, initialDelay = 30000L)
    @Transactional(rollbackFor = Exception.class)
    public void cancelExpiredOrders() {
        long deadline = System.currentTimeMillis() - paymentTimeoutMinutes * 60_000L;
        QueryWrapper<Order> wrapper = new QueryWrapper<>();
        wrapper.eq("status", "1");
        List<Order> pendingOrders = mapper.selectList(wrapper);
        for (Order order : pendingOrders) {
            try {
                long orderTime = Long.parseLong(order.getOrderTime());
                if (orderTime <= deadline) {
                    advanceOrder(order.getId(), "7");
                }
            } catch (Exception e) {
                logger.warn("自动取消超时订单失败，orderId={}", order.getId(), e);
            }
        }
    }

    private Order findByIdempotencyKey(String userId, String idempotencyKey) {
        if (userId == null || idempotencyKey == null || idempotencyKey.trim().isEmpty()) {
            return null;
        }
        QueryWrapper<Order> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId).eq("idempotency_key", idempotencyKey.trim()).last("limit 1");
        return mapper.selectOne(wrapper);
    }

    private boolean isTransitionAllowed(String currentStatus, String targetStatus) {
        if ("1".equals(currentStatus)) {
            return "2".equals(targetStatus) || "7".equals(targetStatus);
        }
        if ("2".equals(currentStatus)) {
            return "3".equals(targetStatus) || "8".equals(targetStatus);
        }
        if ("3".equals(currentStatus)) {
            return "4".equals(targetStatus) || "8".equals(targetStatus);
        }
        if ("4".equals(currentStatus)) {
            return "5".equals(targetStatus);
        }
        if ("5".equals(currentStatus)) {
            return "6".equals(targetStatus);
        }
        if ("8".equals(currentStatus)) {
            return "9".equals(targetStatus) || "3".equals(targetStatus);
        }
        return false;
    }

    private String statusName(String status) {
        String[] names = {"", "待付款", "已付款", "待发货", "已发货", "已收货", "已完成", "已取消", "退款中", "已退款"};
        try {
            return names[Integer.parseInt(status)];
        } catch (Exception e) {
            return "未知状态";
        }
    }

    private void deductInventory(String thingId, String count, Long skuId) {
        Long id = parseThingId(thingId);
        Thing thing = thingMapper.selectById(id);
        if (thing == null) {
            throw new RuntimeException("商品不存在");
        }
        int buyCount = parseCount(count);
        if (skuId != null && thingSkuMapper.deductInventory(skuId, buyCount) == 0) {
            throw new RuntimeException("商品规格库存不足");
        }
        if (thingMapper.deductInventory(id, buyCount) == 0) {
            throw new RuntimeException("商品库存不足");
        }
    }

    private ThingSku getOrderSku(Order order) {
        if (order.getSkuId() == null) {
            return null;
        }
        ThingSku sku = thingSkuMapper.selectById(order.getSkuId());
        if (sku == null
                || order.getThingId() == null
                || !String.valueOf(sku.getThingId()).equals(order.getThingId())
                || sku.getStatus() == null
                || sku.getStatus() != 1) {
            throw new RuntimeException("商品规格不可用");
        }
        return sku;
    }

    private void restoreInventoryForOrder(Order order) {
        int count = parseCount(order.getCount());
        if (order.getSkuId() != null) {
            thingSkuMapper.restoreInventory(order.getSkuId(), count);
        }
        if (order.getThingId() != null) {
            thingMapper.restoreInventory(parseThingId(order.getThingId()), count);
        }
    }

    private Promotion findBestPromotion(Thing thing, double amount) {
        QueryWrapper<Promotion> wrapper = new QueryWrapper<>();
        String now = LocalDateTime.now().toString();
        wrapper.eq("status", 1)
                .le("start_time", now)
                .ge("end_time", now)
                .and(w -> w.eq("scope_type", "ALL")
                        .or().eq("scope_type", "THING").eq("scope_id", thing.getId())
                        .or().eq("scope_type", "CATEGORY").eq("scope_id", thing.getClassificationId()));
        List<Promotion> promotions = promotionMapper.selectList(wrapper);
        Promotion best = null;
        double bestDiscount = 0;
        for (Promotion promotion : promotions) {
            double discount = calculatePromotionDiscount(promotion, amount);
            if (discount > bestDiscount) {
                best = promotion;
                bestDiscount = discount;
            }
        }
        return best;
    }

    private double calculatePromotionDiscount(Promotion promotion, double amount) {
        if (promotion == null) {
            return 0;
        }
        double threshold = parseAmount(promotion.getThresholdAmount());
        if (amount < threshold) {
            return 0;
        }
        if ("FULL_REDUCTION".equals(promotion.getType())) {
            return Math.min(amount, parseAmount(promotion.getDiscountAmount()));
        }
        if ("DISCOUNT".equals(promotion.getType()) || "SECKILL".equals(promotion.getType())) {
            double rate = parseAmount(promotion.getDiscountRate());
            if (rate <= 0 || rate >= 1) {
                return 0;
            }
            return Math.min(amount, amount * (1 - rate));
        }
        return 0;
    }

    private Long parseThingId(String thingId) {
        if (thingId == null || thingId.trim().isEmpty()) {
            throw new RuntimeException("商品不存在");
        }
        try {
            return Long.parseLong(thingId);
        } catch (NumberFormatException e) {
            throw new RuntimeException("商品不存在");
        }
    }

    private double getTotalPaidAmount(String userId) {
        QueryWrapper<Order> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId).eq("status", "2");
        List<Order> paidOrders = mapper.selectList(wrapper);
        double total = 0;
        for (Order order : paidOrders) {
            total += parseAmount(order.getPrice());
        }
        return total;
    }

    private int getMemberPoints(String userId) {
        try {
            return jdbcTemplate.queryForObject(
                    "select case when level_expire_time is not null and level_expire_time < now() then 0 " +
                            "else coalesce(growth_value, 0) end from b_user where id = ?",
                    Integer.class, Long.parseLong(userId));
        } catch (Exception e) {
            return 0;
        }
    }

    private int parseCount(String count) {
        if (count == null || count.trim().isEmpty()) {
            return 1;
        }
        try {
            return Math.max(1, Integer.parseInt(count));
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    private double parseAmount(String value) {
        if (value == null || value.trim().isEmpty()) {
            return 0;
        }
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    @Override
    public Order getOrderByOrderNumber(String orderNumber) {
        QueryWrapper<Order> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("order_number", orderNumber);
        return mapper.selectOne(queryWrapper);
    }

    @Override
    public Order getOrderById(Long id) {
        return mapper.selectById(id);
    }
}
