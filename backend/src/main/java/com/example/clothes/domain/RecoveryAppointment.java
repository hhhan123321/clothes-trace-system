package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("recovery_appointment")
public class RecoveryAppointment {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String appointmentNo;
    private Long userId;
    private LocalDateTime appointmentTime;
    private String address;
    private String contactPerson;
    private String contactPhone;
    private String remark;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
