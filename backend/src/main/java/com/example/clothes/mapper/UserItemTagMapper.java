package com.example.clothes.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.clothes.domain.UserItemTag;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface UserItemTagMapper extends BaseMapper<UserItemTag> {

    @Insert("INSERT INTO user_item_tag(item_id, tag_id) VALUES(#{itemId}, #{tagId})")
    int bind(Long itemId, Long tagId);

    @Delete("DELETE FROM user_item_tag WHERE item_id = #{itemId}")
    int clearByItem(Long itemId);

    @Select("SELECT tag_id FROM user_item_tag WHERE item_id = #{itemId}")
    List<Long> selectTagIds(Long itemId);
}
