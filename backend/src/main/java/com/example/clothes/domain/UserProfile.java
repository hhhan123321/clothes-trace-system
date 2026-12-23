package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("user_profile")
public class UserProfile {
    @TableId(type = IdType.INPUT)
    private Long userId;
    private String avatarUrl;
    private String defaultAddress;
    private String contactPerson;
    private String contactPhone;
    private Integer verified;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
