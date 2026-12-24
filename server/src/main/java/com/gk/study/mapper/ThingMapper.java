package com.gk.study.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gk.study.entity.Thing;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ThingMapper extends BaseMapper<Thing> {
    @Update("UPDATE b_thing SET repertory = " +
            "CAST(CAST(COALESCE(NULLIF(repertory, ''), '0') AS UNSIGNED) - #{count} AS CHAR) " +
            "WHERE id = #{thingId} " +
            "AND CAST(COALESCE(NULLIF(repertory, ''), '0') AS UNSIGNED) >= #{count}")
    int deductInventory(@Param("thingId") Long thingId, @Param("count") int count);

    @Update("UPDATE b_thing SET repertory = " +
            "CAST(CAST(COALESCE(NULLIF(repertory, ''), '0') AS UNSIGNED) + #{count} AS CHAR) " +
            "WHERE id = #{thingId}")
    int restoreInventory(@Param("thingId") Long thingId, @Param("count") int count);
}
