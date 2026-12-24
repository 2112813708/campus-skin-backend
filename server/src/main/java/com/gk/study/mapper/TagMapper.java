package com.gk.study.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gk.study.entity.Tag;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface TagMapper extends BaseMapper<Tag> {

    @Select("select t.id,t.title,t.create_time,t.tag_type,count(tt.thing_id) as product_count " +
            "from b_tag t left join b_thing_tag tt on tt.tag_id=t.id " +
            "group by t.id,t.title,t.create_time,t.tag_type order by t.id")
    List<Tag> listWithProductCount();
}
