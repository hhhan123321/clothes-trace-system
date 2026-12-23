package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("service_review")
public class ServiceReview {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long workOrderId;
    private Long courierUserId;
    private Long userId;
    private Integer rating;
    private String comment;
    private LocalDateTime createdAt;
}
