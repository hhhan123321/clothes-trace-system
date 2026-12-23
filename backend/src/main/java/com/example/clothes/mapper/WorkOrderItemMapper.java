package com.example.clothes.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.clothes.domain.WorkOrderItem;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface WorkOrderItemMapper extends BaseMapper<WorkOrderItem> {

    @Insert("INSERT INTO work_order_item(work_order_id, item_id) VALUES(#{workOrderId}, #{itemId})")
    int bind(Long workOrderId, Long itemId);

    @Select("SELECT item_id FROM work_order_item WHERE work_order_id = #{workOrderId}")
    List<Long> selectItemIds(Long workOrderId);
}
