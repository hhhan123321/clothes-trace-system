package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("batch_event")
public class BatchEvent {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long batchId;
    private String batchNo;
    private String eventType;
    private String fromStatus;
    private String toStatus;
    private String actionDesc;
    private BigDecimal weightDelta;
    private Integer quantityDelta;
    private Long operatorId;
    private String relatedOrderNo;
    private String voucherUrl;
    private LocalDateTime createdAt;
}
