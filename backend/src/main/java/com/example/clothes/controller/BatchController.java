package com.example.clothes.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.clothes.common.Result;
import com.example.clothes.domain.Batch;
import com.example.clothes.mapper.BatchMapper;
import com.example.clothes.service.BatchService;
import com.example.clothes.service.TraceService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class BatchController {

    private final BatchMapper batchMapper;
    private final BatchService batchService;
    private final TraceService traceService;

    @GetMapping("/overview")
    public Result<Map<String, Object>> overview() {
        return Result.ok(traceService.overview());
    }

    @GetMapping("/batches")
    public Result<Page<Batch>> list(@RequestParam(defaultValue = "1") long current,
                                    @RequestParam(defaultValue = "20") long size,
                                    @RequestParam(required = false) String status,
                                    @RequestParam(required = false) String keyword,
                                    @RequestParam(defaultValue = "false") boolean lockedOnly) {
        LambdaQueryWrapper<Batch> w = new LambdaQueryWrapper<Batch>()
                .eq(status != null && !status.isBlank(), Batch::getStatus, status)
                .gt(lockedOnly, Batch::getLockedWeightKg, java.math.BigDecimal.ZERO)
                .and(keyword != null && !keyword.isBlank(),
                        q -> q.like(Batch::getBatchNo, keyword).or().like(Batch::getRemark, keyword))
                .orderByDesc(Batch::getCreatedAt);
        return Result.ok(batchMapper.selectPage(new Page<>(current, size), w));
    }

    @GetMapping("/batches/{id}")
    public Result<Batch> detail(@PathVariable Long id) {
        return Result.ok(batchMapper.selectById(id));
    }

    @PostMapping("/batches/recovery")
    public Result<Batch> createRecovery(@RequestBody BatchService.RecoveryCreateReq req) {
        return Result.ok(batchService.createRecovery(req));
    }

    @PostMapping("/batches/transition")
    public Result<Batch> transition(@RequestBody BatchService.TransitionReq req) {
        return Result.ok(batchService.transition(req));
    }

    @PostMapping("/batches/split")
    public Result<Batch> split(@RequestBody BatchService.SortSplitReq req) {
        return Result.ok(batchService.sortAndSplit(req));
    }

    @PostMapping("/batches/sterilize")
    public Result<Batch> sterilize(@RequestParam Long batchId,
                                   @RequestParam String methodCode,
                                   @RequestParam(defaultValue = "true") boolean qualified,
                                   @RequestParam(required = false) String remark) {
        return Result.ok(batchService.sterilize(batchId, methodCode, qualified, remark));
    }

    @PostMapping("/batches/scrap")
    public Result<Batch> scrap(@RequestParam Long batchId,
                               @RequestParam String reasonCode,
                               @RequestParam String disposalMethod) {
        return Result.ok(batchService.scrap(batchId, reasonCode, disposalMethod));
    }

    @GetMapping("/batches/trace/{batchNo}")
    public Result<Map<String, Object>> trace(@PathVariable String batchNo) {
        return Result.ok(traceService.trace(batchNo));
    }
}
