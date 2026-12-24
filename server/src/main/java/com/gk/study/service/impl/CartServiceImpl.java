package com.gk.study.service.impl;

import com.gk.study.service.CartService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class CartServiceImpl implements CartService {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Override
    public List<Map<String, Object>> list(Long userId) {
        return jdbcTemplate.queryForList(
                "select c.id,c.thing_id,c.sku_id,c.quantity,c.checked,c.create_time,c.update_time," +
                        "t.title,t.cover," +
                        "coalesce(concat(s.spec_name,':',s.spec_value),'默认规格') as spec," +
                        "coalesce(s.price,t.price) as price," +
                        "coalesce(s.stock,cast(t.repertory as unsigned),0) as stock " +
                        "from b_cart_item c join b_thing t on t.id=c.thing_id " +
                        "left join b_thing_sku s on s.id=c.sku_id " +
                        "where c.user_id=? order by c.update_time desc",
                userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void save(Long userId, Long thingId, Long skuId, Integer quantity) {
        int amount = quantity == null ? 1 : Math.max(1, Math.min(quantity, 99));
        long sku = skuId == null ? 0L : skuId;
        jdbcTemplate.update(
                "insert into b_cart_item(user_id,thing_id,sku_id,quantity,checked,create_time,update_time) " +
                        "values(?,?,?,?,1,now(),now()) " +
                        "on duplicate key update quantity=least(99,quantity+values(quantity)),checked=1,update_time=now()",
                userId, thingId, sku, amount);
    }

    @Override
    public void update(Long userId, Long id, Integer quantity, Integer checked) {
        if (quantity != null) {
            jdbcTemplate.update(
                    "update b_cart_item set quantity=?,update_time=now() where id=? and user_id=?",
                    Math.max(1, Math.min(quantity, 99)), id, userId);
        }
        if (checked != null) {
            jdbcTemplate.update(
                    "update b_cart_item set checked=?,update_time=now() where id=? and user_id=?",
                    checked == 1 ? 1 : 0, id, userId);
        }
    }

    @Override
    public void delete(Long userId, Long id) {
        jdbcTemplate.update("delete from b_cart_item where id=? and user_id=?", id, userId);
    }

    @Override
    public void clear(Long userId) {
        jdbcTemplate.update("delete from b_cart_item where user_id=?", userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removePurchased(Long userId, List<Long> thingIds) {
        if (userId == null || thingIds == null || thingIds.isEmpty()) {
            return;
        }
        StringBuilder placeholders = new StringBuilder();
        java.util.List<Object> args = new java.util.ArrayList<>();
        args.add(userId);
        for (Long thingId : thingIds) {
            if (thingId == null) {
                continue;
            }
            if (placeholders.length() > 0) {
                placeholders.append(',');
            }
            placeholders.append('?');
            args.add(thingId);
        }
        if (placeholders.length() == 0) {
            return;
        }
        jdbcTemplate.update(
                "delete from b_cart_item where user_id=? and thing_id in (" + placeholders + ")",
                args.toArray());
    }
}
