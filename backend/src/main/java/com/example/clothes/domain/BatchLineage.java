package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("batch_lineage")
public class BatchLineage {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long parentBatchId;
    private Long childBatchId;
    private Integer relationType;
    private BigDecimal allocatedWeightKg;
    private Integer allocatedQuantity;
    private LocalDateTime createdAt;
}
