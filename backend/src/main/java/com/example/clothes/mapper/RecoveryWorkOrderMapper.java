package com.example.clothes.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.clothes.domain.RecoveryWorkOrder;
import org.apache.ibatis.annotations.Select;

public interface RecoveryWorkOrderMapper extends BaseMapper<RecoveryWorkOrder> {

    @Select("SELECT * FROM recovery_work_order WHERE id = #{id} FOR UPDATE")
    RecoveryWorkOrder selectForUpdate(Long id);
}
