package com.gk.study.service;

import java.util.List;
import java.util.Map;

public interface CartService {
    List<Map<String, Object>> list(Long userId);

    void save(Long userId, Long thingId, Long skuId, Integer quantity);

    void update(Long userId, Long id, Integer quantity, Integer checked);

    void delete(Long userId, Long id);

    void clear(Long userId);

    /**
     * 下单支付成功后，把已购买的商品从购物车移除。
     */
    void removePurchased(Long userId, List<Long> thingIds);
}
