package com.example.clothes.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.clothes.domain.ForumPostLike;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Select;

public interface ForumPostLikeMapper extends BaseMapper<ForumPostLike> {

    @Insert("INSERT IGNORE INTO forum_post_like(post_id, user_id) VALUES(#{postId}, #{userId})")
    int bind(Long postId, Long userId);

    @Delete("DELETE FROM forum_post_like WHERE post_id = #{postId} AND user_id = #{userId}")
    int unbind(Long postId, Long userId);

    @Select("SELECT COUNT(*) FROM forum_post_like WHERE post_id = #{postId}")
    int countByPost(Long postId);
}
