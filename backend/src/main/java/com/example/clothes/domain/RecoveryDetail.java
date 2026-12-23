package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;

@Data
@TableName("recovery_detail")
public class RecoveryDetail {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long batchId;
    private Long categoryId;
    private BigDecimal weightKg;
    private Integer quantity;
}
