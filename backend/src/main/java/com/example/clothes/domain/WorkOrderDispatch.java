package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("work_order_dispatch")
public class WorkOrderDispatch {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long workOrderId;
    private Long courierUserId;
    private Integer routeOrder;
    private Long assignedBy;
    private String status;
    private LocalDateTime assignedAt;
    private String remark;
}
