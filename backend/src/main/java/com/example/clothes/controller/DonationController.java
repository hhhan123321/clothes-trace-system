package com.example.clothes.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.clothes.common.Result;
import com.example.clothes.domain.DonationOutbound;
import com.example.clothes.domain.DonationRequest;
import com.example.clothes.domain.OutboundDetail;
import com.example.clothes.domain.Receipt;
import com.example.clothes.mapper.DonationOutboundMapper;
import com.example.clothes.mapper.DonationRequestMapper;
import com.example.clothes.mapper.OutboundDetailMapper;
import com.example.clothes.mapper.ReceiptMapper;
import com.example.clothes.service.DonationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/donation")
@RequiredArgsConstructor
public class DonationController {

    private final DonationService donationService;
    private final DonationRequestMapper requestMapper;
    private final DonationOutboundMapper outboundMapper;
    private final OutboundDetailMapper detailMapper;
    private final ReceiptMapper receiptMapper;

    @GetMapping("/requests")
    public Result<Page<DonationRequest>> listRequests(@RequestParam(defaultValue = "1") long current,
                                                      @RequestParam(defaultValue = "20") long size,
                                                      @RequestParam(required = false) String status) {
        return Result.ok(requestMapper.selectPage(new Page<>(current, size),
                new LambdaQueryWrapper<DonationRequest>()
                        .eq(status != null && !status.isBlank(), DonationRequest::getStatus, status)
                        .orderByDesc(DonationRequest::getCreatedAt)));
    }

    @PostMapping("/requests")
    public Result<DonationRequest> submit(@RequestBody DonationService.RequestCreate req) {
        return Result.ok(donationService.submitRequest(req));
    }

    @PostMapping("/requests/{id}/approve")
    public Result<DonationRequest> approve(@PathVariable Long id,
                                           @RequestBody List<DonationService.Allocation> allocations) {
        return Result.ok(donationService.approveRequest(id, allocations));
    }

    @PostMapping("/requests/{id}/reject")
    public Result<DonationRequest> reject(@PathVariable Long id, @RequestParam String comment) {
        return Result.ok(donationService.rejectRequest(id, comment));
    }

    @GetMapping("/outbounds")
    public Result<Page<DonationOutbound>> listOutbounds(@RequestParam(defaultValue = "1") long current,
                                                        @RequestParam(defaultValue = "20") long size) {
        return Result.ok(outboundMapper.selectPage(new Page<>(current, size),
                new LambdaQueryWrapper<DonationOutbound>().orderByDesc(DonationOutbound::getCreatedAt)));
    }

    @GetMapping("/outbounds/{id}/detail")
    public Result<Map<String, Object>> outboundDetail(@PathVariable Long id) {
        List<OutboundDetail> details = detailMapper.selectList(new LambdaQueryWrapper<OutboundDetail>()
                .eq(OutboundDetail::getOutboundId, id));
        Receipt receipt = receiptMapper.selectOne(new LambdaQueryWrapper<Receipt>()
                .eq(Receipt::getOutboundId, id).last("LIMIT 1"));
        return Result.ok(Map.of("outbound", outboundMapper.selectById(id),
                "details", details, "receipt", receipt == null ? "" : receipt));
    }

    @GetMapping("/requests/{id}/locked-batches")
    public Result<List<com.example.clothes.domain.Batch>> lockedBatches(@PathVariable Long id) {
        return Result.ok(donationService.lockedBatchesForRequest(id));
    }

    @PostMapping("/outbounds")
    public Result<DonationOutbound> outbound(@RequestBody DonationService.OutboundCreate req) {
        return Result.ok(donationService.outbound(req));
    }

    @PostMapping("/outbounds/{id}/sign")
    public Result<Receipt> sign(@PathVariable Long id, @RequestBody DonationService.SignReq req) {
        req.setOutboundId(id);
        return Result.ok(donationService.sign(req));
    }
}
