package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("receipt")
public class Receipt {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long outboundId;
    private Long receiverUserId;
    private BigDecimal signedWeightKg;
    private Integer signedQuantity;
    private String diffReason;
    private String voucherUrl;
    private LocalDateTime signedAt;
    private String remark;
}
