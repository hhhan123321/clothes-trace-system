package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("forum_post_like")
public class ForumPostLike {
    private Long postId;
    private Long userId;
    private LocalDateTime createdAt;
}
