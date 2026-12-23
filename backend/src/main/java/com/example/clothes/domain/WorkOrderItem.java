package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("work_order_item")
public class WorkOrderItem {
    private Long workOrderId;
    private Long itemId;
}
