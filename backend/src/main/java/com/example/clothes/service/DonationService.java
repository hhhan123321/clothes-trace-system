package com.example.clothes.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.clothes.common.BatchStatus;
import com.example.clothes.common.BizException;
import com.example.clothes.domain.*;
import com.example.clothes.mapper.*;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 捐赠业务服务：机构在线申请、审批锁定库存、批次出库、受赠签收。
 * 库存三段式流转：available -> locked（审批）-> 实际扣减（出库）。
 */
@Service
@RequiredArgsConstructor
public class DonationService {

    private final DonationRequestMapper requestMapper;
    private final DonationOutboundMapper outboundMapper;
    private final OutboundDetailMapper detailMapper;
    private final ReceiptMapper receiptMapper;
    private final RecipientOrgMapper orgMapper;
    private final BatchMapper batchMapper;
    private final BatchEventMapper eventMapper;
    private final BatchService batchService;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    @Data
    public static class RequestCreate {
        private Long orgId;
        private Long applicantUserId;
        private Long categoryId;
        private BigDecimal requiredWeightKg;
        private Integer requiredQuantity;
        private String purpose;
        private LocalDate expectedDate;
    }

    @Data
    public static class Allocation {
        private Long batchId;
        private BigDecimal weightKg;
        private Integer quantity;
    }

    @Data
    public static class OutboundCreate {
        private Long requestId;
        private Long orgId;
        private String remark;
        private List<Allocation> allocations;
    }

    @Data
    public static class SignReq {
        private Long outboundId;
        private BigDecimal signedWeightKg;
        private Integer signedQuantity;
        private String diffReason;
        private String voucherUrl;
        private String remark;
    }

    private String generateNo(String prefix) {
        String head = prefix + "-" + LocalDate.now().format(DATE_FMT) + "-";
        // 申请单与出库单各自按当日数量递增；数据库唯一索引兜底防重
        if ("REQ".equals(prefix)) {
            Long count = requestMapper.selectCount(new LambdaQueryWrapper<DonationRequest>()
                    .likeRight(DonationRequest::getRequestNo, head));
            return String.format("%s%03d", head, (count == null ? 0 : count) + 1);
        }
        Long count = outboundMapper.selectCount(new LambdaQueryWrapper<DonationOutbound>()
                .likeRight(DonationOutbound::getOutboundNo, head));
        return String.format("%s%03d", head, (count == null ? 0 : count) + 1);
    }

    @Transactional(rollbackFor = Exception.class)
    public DonationRequest submitRequest(RequestCreate req) {
        if (orgMapper.selectById(req.getOrgId()) == null) throw new BizException("受赠机构不存在");
        if (req.getRequiredWeightKg() == null || req.getRequiredWeightKg().compareTo(BigDecimal.ZERO) <= 0
                || req.getRequiredQuantity() == null || req.getRequiredQuantity() <= 0) {
            throw new BizException("申请重量与件数必须大于 0");
        }
        DonationRequest r = new DonationRequest();
        r.setRequestNo(generateNo("REQ"));
        r.setOrgId(req.getOrgId());
        r.setApplicantUserId(req.getApplicantUserId() == null ? batchService.currentOperatorId() : req.getApplicantUserId());
        r.setCategoryId(req.getCategoryId());
        r.setRequiredWeightKg(req.getRequiredWeightKg());
        r.setRequiredQuantity(req.getRequiredQuantity());
        r.setPurpose(req.getPurpose());
        r.setExpectedDate(req.getExpectedDate());
        r.setStatus("PENDING");
        requestMapper.insert(r);
        return r;
    }

    /** 审批通过并锁定指定批次库存，防止并发重复分配 */
    @Transactional(rollbackFor = Exception.class)
    public DonationRequest approveRequest(Long requestId, List<Allocation> allocations) {
        DonationRequest r = requestMapper.selectById(requestId);
        if (r == null) throw new BizException("申请单不存在");
        if (!"PENDING".equals(r.getStatus())) throw new BizException("仅待审批申请可审批");
        if (allocations == null || allocations.isEmpty()) throw new BizException("请指定配发批次");

        for (Allocation a : allocations) {
            Batch b = batchMapper.selectForUpdate(a.getBatchId());
            if (b == null || !BatchStatus.IN_STOCK.name().equals(b.getStatus())) {
                throw new BizException("批次不存在或不在可捐赠库存状态：" + a.getBatchId());
            }
            if (b.getAvailableWeightKg().compareTo(a.getWeightKg()) < 0
                    || b.getAvailableQuantity() < a.getQuantity()) {
                throw new BizException("批次可用库存不足：" + b.getBatchNo());
            }
            if (r.getCategoryId() != null && b.getCategoryId() != null
                    && !r.getCategoryId().equals(b.getCategoryId())) {
                throw new BizException("配发批次品类与申请不符：" + b.getBatchNo());
            }
            b.setAvailableWeightKg(b.getAvailableWeightKg().subtract(a.getWeightKg()));
            b.setAvailableQuantity(b.getAvailableQuantity() - a.getQuantity());
            b.setLockedWeightKg(b.getLockedWeightKg().add(a.getWeightKg()));
            b.setLockedQuantity(b.getLockedQuantity() + a.getQuantity());
            b.setOperatorId(batchService.currentOperatorId());
            batchMapper.updateById(b);
            batchService.recordEvent(b, "ALLOCATE", b.getStatus(), b.getStatus(),
                    "申请单 " + r.getRequestNo() + " 审批通过，锁定 " + a.getWeightKg() + "kg",
                    BigDecimal.ZERO, 0, r.getRequestNo());
        }
        r.setStatus("APPROVED");
        r.setReviewUserId(batchService.currentOperatorId());
        r.setReviewedAt(LocalDateTime.now());
        r.setReviewComment("审批通过，已锁定配发批次");
        requestMapper.updateById(r);
        return r;
    }

    @Transactional(rollbackFor = Exception.class)
    public DonationRequest rejectRequest(Long requestId, String comment) {
        DonationRequest r = requestMapper.selectById(requestId);
        if (r == null) throw new BizException("申请单不存在");
        if (!"PENDING".equals(r.getStatus())) throw new BizException("仅待审批申请可驳回");
        r.setStatus("REJECTED");
        r.setReviewUserId(batchService.currentOperatorId());
        r.setReviewComment(comment);
        r.setReviewedAt(LocalDateTime.now());
        requestMapper.updateById(r);
        return r;
    }

    /** 查询指定申请单审批锁定的批次（依据 ALLOCATE 事件的关联单号，无需额外冗余表） */
    public List<Batch> lockedBatchesForRequest(Long requestId) {
        DonationRequest r = requestMapper.selectById(requestId);
        if (r == null) throw new BizException("申请单不存在");
        List<BatchEvent> events = eventMapper.selectList(new LambdaQueryWrapper<BatchEvent>()
                .eq(BatchEvent::getRelatedOrderNo, r.getRequestNo())
                .eq(BatchEvent::getEventType, "ALLOCATE"));
        List<Long> ids = events.stream().map(BatchEvent::getBatchId).distinct().toList();
        return ids.isEmpty() ? List.of() : batchMapper.selectBatchIds(ids);
    }

    /** 出库配发：从 locked 扣减，同时扣减批次在管实物量，写入出库明细与去向事件 */
    @Transactional(rollbackFor = Exception.class)
    public DonationOutbound outbound(OutboundCreate req) {
        if (req.getAllocations() == null || req.getAllocations().isEmpty()) {
            throw new BizException("请指定出库批次");
        }
        DonationOutbound out = new DonationOutbound();
        out.setOutboundNo(generateNo("OUT"));
        out.setRequestId(req.getRequestId());
        out.setOrgId(req.getOrgId());
        out.setOperatorId(batchService.currentOperatorId());
        out.setStatus("SHIPPED");
        out.setShippedAt(LocalDateTime.now());
        out.setRemark(req.getRemark());
        outboundMapper.insert(out);

        for (Allocation a : req.getAllocations()) {
            Batch b = batchMapper.selectForUpdate(a.getBatchId());
            if (b == null) throw new BizException("批次不存在：" + a.getBatchId());
            BatchStatus.checkTransition(b.getStatus(), BatchStatus.ALLOCATED.name());
            if (b.getLockedWeightKg().compareTo(a.getWeightKg()) < 0
                    || b.getLockedQuantity() < a.getQuantity()) {
                throw new BizException("批次锁定库存不足：" + b.getBatchNo());
            }
            String from = b.getStatus();
            b.setLockedWeightKg(b.getLockedWeightKg().subtract(a.getWeightKg()));
            b.setLockedQuantity(b.getLockedQuantity() - a.getQuantity());
            b.setWeightKg(b.getWeightKg().subtract(a.getWeightKg()));
            b.setQuantity(b.getQuantity() - a.getQuantity());
            b.setStatus(BatchStatus.ALLOCATED.name());
            b.setOperatorId(batchService.currentOperatorId());
            batchMapper.updateById(b);

            OutboundDetail d = new OutboundDetail();
            d.setOutboundId(out.getId());
            d.setBatchId(b.getId());
            d.setWeightKg(a.getWeightKg());
            d.setQuantity(a.getQuantity());
            detailMapper.insert(d);

            batchService.recordEvent(b, "OUTBOUND", from, BatchStatus.ALLOCATED.name(),
                    "出库单 " + out.getOutboundNo() + " 配发至受赠机构",
                    a.getWeightKg().negate(), -a.getQuantity(), out.getOutboundNo());
        }
        if (req.getRequestId() != null) {
            DonationRequest r = requestMapper.selectById(req.getRequestId());
            if (r != null) {
                r.setStatus("ALLOCATED");
                requestMapper.updateById(r);
            }
        }
        return out;
    }

    /** 受赠机构签收：记录实收差异并归档批次 */
    @Transactional(rollbackFor = Exception.class)
    public Receipt sign(SignReq req) {
        DonationOutbound out = outboundMapper.selectById(req.getOutboundId());
        if (out == null) throw new BizException("出库单不存在");
        if (!"SHIPPED".equals(out.getStatus())) throw new BizException("该出库单已签收");

        List<OutboundDetail> details = detailMapper.selectList(new LambdaQueryWrapper<OutboundDetail>()
                .eq(OutboundDetail::getOutboundId, out.getId()));
        BigDecimal expectW = BigDecimal.ZERO;
        int expectQ = 0;
        for (OutboundDetail d : details) {
            expectW = expectW.add(d.getWeightKg());
            expectQ += d.getQuantity();
        }
        boolean diff = expectW.compareTo(req.getSignedWeightKg()) != 0 || expectQ != req.getSignedQuantity();
        if (diff && (req.getDiffReason() == null || req.getDiffReason().isBlank())) {
            throw new BizException("实收与出库不一致，必须填写差异原因");
        }

        Receipt receipt = new Receipt();
        receipt.setOutboundId(out.getId());
        receipt.setReceiverUserId(batchService.currentOperatorId());
        receipt.setSignedWeightKg(req.getSignedWeightKg());
        receipt.setSignedQuantity(req.getSignedQuantity());
        receipt.setDiffReason(diff ? req.getDiffReason() : null);
        receipt.setVoucherUrl(req.getVoucherUrl());
        receipt.setSignedAt(LocalDateTime.now());
        receipt.setRemark(req.getRemark());
        receiptMapper.insert(receipt);

        out.setStatus(diff ? "DIFF" : "SIGNED");
        outboundMapper.updateById(out);

        for (OutboundDetail d : details) {
            Batch b = batchMapper.selectForUpdate(d.getBatchId());
            if (b == null) continue;
            String from = b.getStatus();
            b.setStatus(BatchStatus.DONATED.name());
            b.setOperatorId(batchService.currentOperatorId());
            batchMapper.updateById(b);
            batchService.recordEvent(b, "SIGN", from, BatchStatus.DONATED.name(),
                    "受赠机构签收 " + out.getOutboundNo()
                            + (diff ? "（存在差异：" + req.getDiffReason() + "）" : "（数量一致）"),
                    BigDecimal.ZERO, 0, out.getOutboundNo());
        }
        return receipt;
    }
}
