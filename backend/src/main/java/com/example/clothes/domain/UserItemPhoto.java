package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("user_item_photo")
public class UserItemPhoto {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long itemId;
    private String photoUrl;
    private Integer sortOrder;
    private LocalDateTime createdAt;
}
