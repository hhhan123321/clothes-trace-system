package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;

@Data
@TableName("outbound_detail")
public class OutboundDetail {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long outboundId;
    private Long batchId;
    private BigDecimal weightKg;
    private Integer quantity;
}
