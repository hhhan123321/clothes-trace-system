package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("scrap_record")
public class ScrapRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long batchId;
    private String reasonCode;
    private String disposalMethod;
    private BigDecimal weightKg;
    private Integer quantity;
    private Long operatorId;
    private LocalDateTime disposedAt;
    private String remark;
}
