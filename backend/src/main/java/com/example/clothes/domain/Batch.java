package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 批次主档：溯源与库存核心表。
 * weight_kg/quantity 为当前在管实物量；available + locked 为可分配库存，
 * 由 CHECK 约束保证 available + locked <= weight。
 */
@Data
@TableName("batch")
public class Batch {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String batchNo;
    private Integer batchType;
    private Integer originType;
    private Long pointId;
    private Long donorId;
    private Long workOrderId;
    private Long categoryId;
    private String gradeCode;
    private BigDecimal weightKg;
    private Integer quantity;
    private BigDecimal availableWeightKg;
    private Integer availableQuantity;
    private BigDecimal lockedWeightKg;
    private Integer lockedQuantity;
    private BigDecimal originWeightKg;
    private Integer originQuantity;
    private String status;
    private String warehouseLocation;
    private Long operatorId;
    private String remark;
    @TableLogic
    private Integer deleted;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
