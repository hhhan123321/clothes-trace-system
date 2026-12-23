package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("recovery_work_order")
public class RecoveryWorkOrder {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String workOrderNo;
    private Long appointmentId;
    private Long userId;
    private LocalDateTime appointmentTime;
    private String address;
    private String contactPerson;
    private String contactPhone;
    private Integer routeOrder;
    private Long courierUserId;
    private String status;
    private LocalDateTime completedAt;
    private String remark;
    @TableLogic
    private Integer deleted;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
