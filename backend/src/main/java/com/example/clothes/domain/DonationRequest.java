package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("donation_request")
public class DonationRequest {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String requestNo;
    private Long orgId;
    private Long applicantUserId;
    private Long categoryId;
    private BigDecimal requiredWeightKg;
    private Integer requiredQuantity;
    private String purpose;
    private LocalDate expectedDate;
    private String status;
    private Long reviewUserId;
    private String reviewComment;
    private LocalDateTime reviewedAt;
    @TableLogic
    private Integer deleted;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
