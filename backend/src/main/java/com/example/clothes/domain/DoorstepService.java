package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("doorstep_service")
public class DoorstepService {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long workOrderId;
    private Long courierUserId;
    private BigDecimal actualWeightKg;
    private Integer actualQuantity;
    private String photoUrl;
    private String remark;
    private LocalDateTime completedAt;
}
