package com.example.clothes.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.clothes.common.BizException;
import com.example.clothes.domain.Batch;
import com.example.clothes.domain.BatchEvent;
import com.example.clothes.domain.SysUser;
import com.example.clothes.mapper.BatchEventMapper;
import com.example.clothes.mapper.BatchMapper;
import com.example.clothes.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 批次溯源与运营统计服务 */
@Service
@RequiredArgsConstructor
public class TraceService {

    private final BatchMapper batchMapper;
    private final BatchEventMapper eventMapper;
    private final SysUserMapper userMapper;
    private final JdbcTemplate jdbcTemplate;

    /** 聚合正向去向、反向来源与完整事件时间线 */
    public Map<String, Object> trace(String batchNo) {
        Batch batch = batchMapper.selectOne(new LambdaQueryWrapper<Batch>()
                .eq(Batch::getBatchNo, batchNo)
                .eq(Batch::getDeleted, 0)
                .last("LIMIT 1"));
        if (batch == null) throw new BizException("批次号不存在：" + batchNo);

        List<BatchEvent> events = eventMapper.selectList(new LambdaQueryWrapper<BatchEvent>()
                .eq(BatchEvent::getBatchId, batch.getId())
                .orderByAsc(BatchEvent::getCreatedAt)
                .orderByAsc(BatchEvent::getId));
        for (BatchEvent e : events) {
            if (e.getOperatorId() != null) {
                SysUser u = userMapper.selectById(e.getOperatorId());
                if (u != null) e.setActionDesc(e.getActionDesc() + "【操作人：" + u.getRealName() + "】");
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("batch", batch);
        result.put("upstream", batchMapper.traceUp(batchNo));
        result.put("downstream", batchMapper.traceDown(batchNo));
        result.put("events", events);
        return result;
    }

    /** 运营看板：直接通过 SQL 聚合，体现统计口径与业务表设计 */
    public Map<String, Object> overview() {
        Map<String, Object> m = new HashMap<>();
        m.put("recoveryBatchCount", jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM batch WHERE deleted = 0 AND batch_type = 1", Long.class));
        m.put("recoveryWeightKg", jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(origin_weight_kg), 0) FROM batch WHERE deleted = 0 AND batch_type = 1",
                java.math.BigDecimal.class));
        m.put("inStockBatchCount", jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM batch WHERE deleted = 0 AND status = 'IN_STOCK'", Long.class));
        m.put("inStockWeightKg", jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(available_weight_kg), 0) FROM batch WHERE deleted = 0 AND status = 'IN_STOCK'",
                java.math.BigDecimal.class));
        m.put("donatedWeightKg", jdbcTemplate.queryForObject(
                "SELECT COALESCE(ABS(SUM(weight_delta)), 0) FROM batch_event WHERE event_type = 'OUTBOUND'",
                java.math.BigDecimal.class));
        m.put("scrappedWeightKg", jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(weight_kg), 0) FROM scrap_record", java.math.BigDecimal.class));
        m.put("pendingRequestCount", jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM donation_request WHERE deleted = 0 AND status = 'PENDING'", Long.class));
        return m;
    }
}
