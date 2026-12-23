package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("user_item_tag")
public class UserItemTag {
    private Long itemId;
    private Long tagId;
    private LocalDateTime createdAt;
}
