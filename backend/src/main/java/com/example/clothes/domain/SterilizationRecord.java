package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("sterilization_record")
public class SterilizationRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long batchId;
    private String methodCode;
    private Long operatorId;
    private LocalDateTime sterilizedAt;
    private LocalDateTime validUntil;
    private Integer result;
    private String remark;
}
