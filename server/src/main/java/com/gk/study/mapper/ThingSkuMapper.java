package com.gk.study.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gk.study.entity.ThingSku;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ThingSkuMapper extends BaseMapper<ThingSku> {

    @Update("UPDATE b_thing_sku SET stock = stock - #{count} " +
            "WHERE id = #{skuId} AND status = 1 AND stock >= #{count}")
    int deductInventory(@Param("skuId") Long skuId, @Param("count") int count);

    @Update("UPDATE b_thing_sku SET stock = stock + #{count} WHERE id = #{skuId}")
    int restoreInventory(@Param("skuId") Long skuId, @Param("count") int count);
}
