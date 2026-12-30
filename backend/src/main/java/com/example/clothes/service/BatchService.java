package com.example.clothes.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.clothes.common.BatchStatus;
import com.example.clothes.common.BizException;
import com.example.clothes.domain.*;
import com.example.clothes.mapper.*;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 批次生命周期服务：覆盖回收登记、状态流转、分拣拆批、消杀、入库与报废。
 * 所有跨表写操作在同一事务内完成，并通过 selectForUpdate 行锁 + 守恒校验保证一致性。
 */
@Service
@RequiredArgsConstructor
public class BatchService {

    private final BatchMapper batchMapper;
    private final BatchEventMapper eventMapper;
    private final BatchLineageMapper lineageMapper;
    private final RecoveryDetailMapper recoveryDetailMapper;
    private final SortingRecordMapper sortingRecordMapper;
    private final SterilizationRecordMapper sterilizationRecordMapper;
    private final ScrapRecordMapper scrapRecordMapper;
    private final CollectionPointMapper collectionPointMapper;
    private final DonorMapper donorMapper;
    private final ThankLetterMapper thankLetterMapper;
    private final SysUserMapper userMapper;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    @Data
    public static class RecoveryCreateReq {
        private Long pointId;
        private String donorName;
        private String donorPhone;
        private BigDecimal weightKg;
        private Integer quantity;
        private String remark;
        private List<CategoryLine> details;
    }

    @Data
    public static class CategoryLine {
        private Long categoryId;
        private BigDecimal weightKg;
        private Integer quantity;
    }

    @Data
    public static class SplitLine {
        private Long categoryId;
        private String gradeCode;
        private BigDecimal weightKg;
        private Integer quantity;
    }

    @Data
    public static class SortSplitReq {
        private Long parentBatchId;
        private List<SplitLine> children;
        private BigDecimal scrapWeightKg = BigDecimal.ZERO;
        private Integer scrapQuantity = 0;
        private String lossReason;
        private String remark;
    }

    @Data
    public static class TransitionReq {
        private Long batchId;
        private String eventType;
        private String toStatus;
        private String actionDesc;
        private String warehouseLocation;
    }

    /** 生成全局唯一业务批次号：前缀-YYYYMMDD-代码-NNN */
    public String generateBatchNo(String prefix, String code) {
        String date = LocalDate.now().format(DATE_FMT);
        String head = prefix + "-" + date + "-" + code + "-";
        Long count = batchMapper.selectCount(new LambdaQueryWrapper<Batch>()
                .likeRight(Batch::getBatchNo, head));
        return String.format("%s%03d", head, (count == null ? 0 : count) + 1);
    }

    /** 感谢信编号独立按 thank_letter 表最大序号递增，避免重复实名登记时与历史编号冲突 */
    private String generateThankLetterNo() {
        String head = "THK-" + LocalDate.now().format(DATE_FMT) + "-DON-";
        ThankLetter last = thankLetterMapper.selectOne(new LambdaQueryWrapper<ThankLetter>()
                .likeRight(ThankLetter::getLetterNo, head)
                .orderByDesc(ThankLetter::getLetterNo)
                .last("LIMIT 1"));
        int next = 1;
        if (last != null && last.getLetterNo() != null && last.getLetterNo().startsWith(head)) {
            try {
                next = Integer.parseInt(last.getLetterNo().substring(head.length())) + 1;
            } catch (NumberFormatException ignored) {
                next = 1;
            }
        }
        return String.format("%s%03d", head, next);
    }

    public Long currentOperatorId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null) return null;
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, auth.getName()).last("LIMIT 1"));
        return user == null ? null : user.getId();
    }

    /** 追加批次事件日志（与业务 UPDATE 处于同一事务） */
    public void recordEvent(Batch batch, String eventType, String fromStatus, String toStatus,
                            String actionDesc, BigDecimal weightDelta, Integer quantityDelta,
                            String relatedOrderNo) {
        BatchEvent ev = new BatchEvent();
        ev.setBatchId(batch.getId());
        ev.setBatchNo(batch.getBatchNo());
        ev.setEventType(eventType);
        ev.setFromStatus(fromStatus);
        ev.setToStatus(toStatus);
        ev.setActionDesc(actionDesc);
        ev.setWeightDelta(weightDelta);
        ev.setQuantityDelta(quantityDelta);
        ev.setOperatorId(currentOperatorId());
        ev.setRelatedOrderNo(relatedOrderNo);
        ev.setCreatedAt(LocalDateTime.now());
        eventMapper.insert(ev);
    }

    /** 回收登记：可选实名捐赠，同步生成感谢信与品类构成明细 */
    @Transactional(rollbackFor = Exception.class)
    public Batch createRecovery(RecoveryCreateReq req) {
        if (req.getWeightKg() == null || req.getWeightKg().compareTo(BigDecimal.ZERO) <= 0
                || req.getQuantity() == null || req.getQuantity() <= 0) {
            throw new BizException("回收重量与件数必须大于 0");
        }
        boolean isNamedDonor = req.getDonorName() != null && !req.getDonorName().isBlank();
        if (!isNamedDonor && req.getPointId() == null) {
            throw new BizException("回收箱清运必须指定回收点；实名捐赠请填写捐赠人姓名");
        }

        String code;
        if (isNamedDonor) {
            code = "DON";
        } else {
            CollectionPoint point = collectionPointMapper.selectById(req.getPointId());
            if (point == null) throw new BizException("回收点不存在");
            code = point.getPointCode();
        }

        Batch batch = new Batch();
        batch.setBatchNo(generateBatchNo("RK", code));
        batch.setBatchType(1);
        batch.setOriginType(isNamedDonor ? 2 : 1);
        batch.setPointId(isNamedDonor ? null : req.getPointId());
        batch.setWeightKg(req.getWeightKg());
        batch.setQuantity(req.getQuantity());
        batch.setAvailableWeightKg(BigDecimal.ZERO);
        batch.setAvailableQuantity(0);
        batch.setLockedWeightKg(BigDecimal.ZERO);
        batch.setLockedQuantity(0);
        batch.setOriginWeightKg(req.getWeightKg());
        batch.setOriginQuantity(req.getQuantity());
        batch.setStatus(BatchStatus.CREATED.name());
        batch.setOperatorId(currentOperatorId());
        batch.setRemark(req.getRemark());
        batchMapper.insert(batch);

        if (req.getDetails() != null && !req.getDetails().isEmpty()) {
            BigDecimal sumWeight = BigDecimal.ZERO;
            int sumQty = 0;
            for (CategoryLine line : req.getDetails()) {
                RecoveryDetail d = new RecoveryDetail();
                d.setBatchId(batch.getId());
                d.setCategoryId(line.getCategoryId());
                d.setWeightKg(line.getWeightKg());
                d.setQuantity(line.getQuantity());
                recoveryDetailMapper.insert(d);
                sumWeight = sumWeight.add(line.getWeightKg());
                sumQty += line.getQuantity();
            }
            if (sumWeight.compareTo(req.getWeightKg()) != 0 || sumQty != req.getQuantity()) {
                throw new BizException("品类构成明细合计与批次总量不一致");
            }
        }

        String relatedNo = null;
        if (isNamedDonor) {
            Donor donor = new Donor();
            donor.setDonorName(req.getDonorName().trim());
            donor.setPhone(req.getDonorPhone());
            donor.setDonorType(1);
            donorMapper.insert(donor);
            batch.setDonorId(donor.getId());
            batchMapper.updateById(batch);

            String letterNo = generateThankLetterNo();
            ThankLetter letter = new ThankLetter();
            letter.setLetterNo(letterNo);
            letter.setBatchId(batch.getId());
            letter.setDonorId(donor.getId());
            letter.setDonorNameSnapshot(donor.getDonorName());
            letter.setIssuedAt(LocalDateTime.now());
            letter.setContent("感谢您捐赠旧衣物 " + req.getWeightKg() + " 公斤（" + req.getQuantity()
                    + " 件），批次号 " + batch.getBatchNo() + "，我们将妥善分拣消毒并送达需要的人。");
            letter.setStatus(1);
            thankLetterMapper.insert(letter);
            relatedNo = letterNo;
        }

        recordEvent(batch, "CREATE", null, BatchStatus.CREATED.name(),
                "回收登记完成，生成批次 " + batch.getBatchNo(),
                req.getWeightKg(), req.getQuantity(), relatedNo);
        return batch;
    }

    /** 通用状态迁移：清运、入库复称、消杀、归档等单批次作业 */
    @Transactional(rollbackFor = Exception.class)
    public Batch transition(TransitionReq req) {
        Batch batch = batchMapper.selectForUpdate(req.getBatchId());
        if (batch == null) throw new BizException("批次不存在");
        String from = batch.getStatus();
        BatchStatus.checkTransition(from, req.getToStatus());

        batch.setStatus(req.getToStatus());
        batch.setOperatorId(currentOperatorId());
        if (req.getWarehouseLocation() != null) {
            batch.setWarehouseLocation(req.getWarehouseLocation());
        }
        if (BatchStatus.IN_STOCK.name().equals(req.getToStatus())) {
            batch.setAvailableWeightKg(batch.getWeightKg());
            batch.setAvailableQuantity(batch.getQuantity());
        }
        batchMapper.updateById(batch);
        recordEvent(batch, req.getEventType() == null ? "TRANSITION" : req.getEventType(),
                from, req.getToStatus(),
                req.getActionDesc() == null ? "状态变更：" + from + " -> " + req.getToStatus() : req.getActionDesc(),
                BigDecimal.ZERO, 0, null);
        return batch;
    }

    /** 分拣拆批：事务内锁定父批次，校验 Σ子批次 + 损耗 = 父批次，写血缘与事件 */
    @Transactional(rollbackFor = Exception.class)
    public Batch sortAndSplit(SortSplitReq req) {
        Batch parent = batchMapper.selectForUpdate(req.getParentBatchId());
        if (parent == null) throw new BizException("父批次不存在");
        if (parent.getAvailableWeightKg().compareTo(BigDecimal.ZERO) != 0
                || parent.getAvailableQuantity() != 0
                || parent.getLockedWeightKg().compareTo(BigDecimal.ZERO) != 0) {
            throw new BizException("父批次存在已分配库存，不能拆分");
        }
        BatchStatus.checkTransition(parent.getStatus(), BatchStatus.SORTED.name());
        if (req.getChildren() == null || req.getChildren().isEmpty()) {
            throw new BizException("拆批至少需要生成一个子批次");
        }

        BigDecimal scrapW = req.getScrapWeightKg() == null ? BigDecimal.ZERO : req.getScrapWeightKg();
        int scrapQ = req.getScrapQuantity() == null ? 0 : req.getScrapQuantity();
        if (scrapW.compareTo(BigDecimal.ZERO) < 0 || scrapQ < 0) {
            throw new BizException("损耗不能为负数");
        }
        if ((scrapW.compareTo(BigDecimal.ZERO) > 0 || scrapQ > 0)
                && (req.getLossReason() == null || req.getLossReason().isBlank())) {
            throw new BizException("存在分拣损耗/剔除时，必须填写原因");
        }

        BigDecimal childWeight = BigDecimal.ZERO;
        int childQty = 0;
        for (SplitLine line : req.getChildren()) {
            if (line.getWeightKg() == null || line.getWeightKg().compareTo(BigDecimal.ZERO) <= 0
                    || line.getQuantity() == null || line.getQuantity() <= 0) {
                throw new BizException("子批次重量与件数必须大于 0");
            }
            childWeight = childWeight.add(line.getWeightKg());
            childQty += line.getQuantity();
        }
        if (childWeight.add(scrapW).compareTo(parent.getWeightKg()) != 0
                || childQty + scrapQ != parent.getQuantity()) {
            throw new BizException("批次守恒校验失败：子批次合计 + 损耗必须等于父批次（"
                    + parent.getWeightKg() + "kg / " + parent.getQuantity() + "件）");
        }

        String from = parent.getStatus();
        parent.setWeightKg(BigDecimal.ZERO);
        parent.setQuantity(0);
        parent.setStatus(BatchStatus.SORTED.name());
        parent.setOperatorId(currentOperatorId());
        batchMapper.updateById(parent);

        SortingRecord sorting = new SortingRecord();
        sorting.setParentBatchId(parent.getId());
        sorting.setOperatorId(currentOperatorId());
        sorting.setSortedWeightKg(childWeight);
        sorting.setSortedQuantity(childQty);
        sorting.setScrapWeightKg(scrapW);
        sorting.setScrapQuantity(scrapQ);
        sorting.setLossReason(req.getLossReason());
        sorting.setSortedAt(LocalDateTime.now());
        sorting.setRemark(req.getRemark());
        sortingRecordMapper.insert(sorting);

        for (SplitLine line : req.getChildren()) {
            Batch child = new Batch();
            child.setBatchNo(generateBatchNo("SORT", "S"));
            child.setBatchType(2);
            child.setOriginType(parent.getOriginType());
            child.setPointId(parent.getPointId());
            child.setDonorId(parent.getDonorId());
            child.setCategoryId(line.getCategoryId());
            child.setGradeCode(line.getGradeCode());
            child.setWeightKg(line.getWeightKg());
            child.setQuantity(line.getQuantity());
            child.setAvailableWeightKg(BigDecimal.ZERO);
            child.setAvailableQuantity(0);
            child.setLockedWeightKg(BigDecimal.ZERO);
            child.setLockedQuantity(0);
            child.setOriginWeightKg(line.getWeightKg());
            child.setOriginQuantity(line.getQuantity());
            child.setStatus(BatchStatus.SORTED.name());
            child.setOperatorId(currentOperatorId());
            batchMapper.insert(child);

            BatchLineage lineage = new BatchLineage();
            lineage.setParentBatchId(parent.getId());
            lineage.setChildBatchId(child.getId());
            lineage.setRelationType(1);
            lineage.setAllocatedWeightKg(line.getWeightKg());
            lineage.setAllocatedQuantity(line.getQuantity());
            lineage.setCreatedAt(LocalDateTime.now());
            lineageMapper.insert(lineage);

            recordEvent(child, "CREATE", null, BatchStatus.SORTED.name(),
                    "由父批次 " + parent.getBatchNo() + " 分拣拆出",
                    line.getWeightKg(), line.getQuantity(), parent.getBatchNo());
        }

        recordEvent(parent, "SORT", from, BatchStatus.SORTED.name(),
                "分拣拆批：" + req.getChildren().size() + " 个子批次，损耗 " + scrapW + "kg",
                parent.getWeightKg().negate(), -parent.getQuantity(), null);
        return parent;
    }

    /** 清洗消杀登记：合格方可进入待入库，不合格转报废 */
    @Transactional(rollbackFor = Exception.class)
    public Batch sterilize(Long batchId, String methodCode, boolean qualified, String remark) {
        Batch batch = batchMapper.selectForUpdate(batchId);
        if (batch == null) throw new BizException("批次不存在");
        BatchStatus.checkTransition(batch.getStatus(), BatchStatus.STERILIZED.name());
        String from = batch.getStatus();

        SterilizationRecord rec = new SterilizationRecord();
        rec.setBatchId(batchId);
        rec.setMethodCode(methodCode);
        rec.setOperatorId(currentOperatorId());
        rec.setSterilizedAt(LocalDateTime.now());
        rec.setResult(qualified ? 1 : 0);
        rec.setRemark(remark);
        sterilizationRecordMapper.insert(rec);

        batch.setStatus(BatchStatus.STERILIZED.name());
        batch.setOperatorId(currentOperatorId());
        batchMapper.updateById(batch);
        recordEvent(batch, "STERILIZE", from, BatchStatus.STERILIZED.name(),
                (qualified ? "消杀合格" : "消杀不合格") + "，方式：" + methodCode,
                BigDecimal.ZERO, 0, null);
        return batch;
    }

    /** 报废/资源化处理：实物量与可用量全部归零 */
    @Transactional(rollbackFor = Exception.class)
    public Batch scrap(Long batchId, String reasonCode, String disposalMethod) {
        Batch batch = batchMapper.selectForUpdate(batchId);
        if (batch == null) throw new BizException("批次不存在");
        BatchStatus.checkTransition(batch.getStatus(), BatchStatus.SCRAPPED.name());
        String from = batch.getStatus();

        ScrapRecord rec = new ScrapRecord();
        rec.setBatchId(batchId);
        rec.setReasonCode(reasonCode);
        rec.setDisposalMethod(disposalMethod);
        rec.setWeightKg(batch.getWeightKg());
        rec.setQuantity(batch.getQuantity());
        rec.setOperatorId(currentOperatorId());
        rec.setDisposedAt(LocalDateTime.now());
        scrapRecordMapper.insert(rec);

        BigDecimal w = batch.getWeightKg();
        int q = batch.getQuantity();
        batch.setWeightKg(BigDecimal.ZERO);
        batch.setQuantity(0);
        batch.setAvailableWeightKg(BigDecimal.ZERO);
        batch.setAvailableQuantity(0);
        batch.setLockedWeightKg(BigDecimal.ZERO);
        batch.setLockedQuantity(0);
        batch.setStatus(BatchStatus.SCRAPPED.name());
        batch.setOperatorId(currentOperatorId());
        batchMapper.updateById(batch);
        recordEvent(batch, "SCRAP", from, BatchStatus.SCRAPPED.name(),
                "报废/资源化处理：" + disposalMethod + "，原因：" + reasonCode,
                w.negate(), -q, null);
        return batch;
    }
}
