package com.example.clothes.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.clothes.domain.Batch;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

public interface BatchMapper extends BaseMapper<Batch> {

    /** 正向溯源：由源批次沿 batch_lineage 递归查询全部下游批次 */
    List<Map<String, Object>> traceDown(@Param("batchNo") String batchNo);

    /** 反向溯源：由目标批次沿 batch_lineage 递归查询全部上游源头 */
    List<Map<String, Object>> traceUp(@Param("batchNo") String batchNo);

    /** 行级悲观锁：拆批/合并/审批锁定/出库前锁定批次，保证数量守恒与防超卖 */
    Batch selectForUpdate(@Param("id") Long id);
}
