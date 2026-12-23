package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("sorting_record")
public class SortingRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long parentBatchId;
    private Long operatorId;
    private BigDecimal sortedWeightKg;
    private Integer sortedQuantity;
    private BigDecimal scrapWeightKg;
    private Integer scrapQuantity;
    private String lossReason;
    private LocalDateTime sortedAt;
    private String remark;
}
