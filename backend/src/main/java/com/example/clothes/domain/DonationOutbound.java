package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("donation_outbound")
public class DonationOutbound {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String outboundNo;
    private Long requestId;
    private Long orgId;
    private Long operatorId;
    private String status;
    private LocalDateTime shippedAt;
    private String remark;
    @TableLogic
    private Integer deleted;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
