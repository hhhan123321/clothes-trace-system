package com.example.clothes.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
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
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/** 预约工单、人工分配、上门回收与评价服务；上门完成时在同一事务内生成回收批次 */
@Service
@RequiredArgsConstructor
public class WorkOrderService {

    private final RecoveryAppointmentMapper appointmentMapper;
    private final RecoveryWorkOrderMapper workOrderMapper;
    private final WorkOrderItemMapper workOrderItemMapper;
    private final WorkOrderDispatchMapper dispatchMapper;
    private final DoorstepServiceMapper doorstepMapper;
    private final ServiceReviewMapper reviewMapper;
    private final UserItemMapper userItemMapper;
    private final SysUserMapper userMapper;
    private final BatchMapper batchMapper;
    private final BatchService batchService;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @Data
    public static class AppointmentReq {
        private String appointmentTime;
        private String address;
        private String contactPerson;
        private String contactPhone;
        private List<Long> itemIds;
        private String remark;
    }

    @Data
    public static class AssignReq {
        private Long orderId;
        private Long courierUserId;
        private Integer routeOrder;
        private String remark;
    }

    @Data
    public static class CompleteReq {
        private Long orderId;
        private BigDecimal actualWeightKg;
        private Integer actualQuantity;
        private String photoUrl;
        private String remark;
    }

    @Data
    public static class ReviewReq {
        private Long orderId;
        private Integer rating;
        private String comment;
    }

    private String genNo(String prefix, String table) {
        String head = prefix + "-" + LocalDate.now().format(DATE_FMT) + "-";
        long count;
        if ("APT".equals(prefix)) {
            count = appointmentMapper.selectCount(new LambdaQueryWrapper<RecoveryAppointment>()
                    .likeRight(RecoveryAppointment::getAppointmentNo, head));
        } else {
            count = workOrderMapper.selectCount(new LambdaQueryWrapper<RecoveryWorkOrder>()
                    .likeRight(RecoveryWorkOrder::getWorkOrderNo, head));
        }
        return String.format("%s%03d", head, count + 1);
    }

    private LocalDateTime parseTime(String s) {
        if (s == null || s.isBlank()) throw new BizException("请选择期望上门时间");
        try {
            String norm = s.trim().replace('T', ' ');
            if (norm.length() == 16) return LocalDateTime.parse(norm, TIME_FMT);
            return LocalDateTime.parse(norm.replace(' ', 'T'));
        } catch (Exception e) {
            throw new BizException("上门时间格式应为 yyyy-MM-dd HH:mm");
        }
    }

    /** 在线预约：校验旧物归属与状态，自动生成预约单与工单 */
    @Transactional(rollbackFor = Exception.class)
    public RecoveryWorkOrder createAppointment(AppointmentReq req) {
        Long userId = batchService.currentOperatorId();
        if (userId == null) throw new BizException("请先登录");
        if (req.getItemIds() == null || req.getItemIds().isEmpty()) {
            throw new BizException("请至少选择一件旧物");
        }
        if (req.getAddress() == null || req.getAddress().isBlank()
                || req.getContactPerson() == null || req.getContactPerson().isBlank()) {
            throw new BizException("上门地址与联系人必填");
        }
        LocalDateTime time = parseTime(req.getAppointmentTime());
        for (Long itemId : req.getItemIds()) {
            UserItem item = userItemMapper.selectById(itemId);
            if (item == null || !userId.equals(item.getUserId()) || !"AVAILABLE".equals(item.getStatus())) {
                throw new BizException("旧物不可用或不属于当前用户：" + itemId);
            }
        }

        RecoveryAppointment apt = new RecoveryAppointment();
        apt.setAppointmentNo(genNo("APT", "apt"));
        apt.setUserId(userId);
        apt.setAppointmentTime(time);
        apt.setAddress(req.getAddress().trim());
        apt.setContactPerson(req.getContactPerson().trim());
        apt.setContactPhone(req.getContactPhone());
        apt.setRemark(req.getRemark());
        apt.setStatus("CONVERTED");
        appointmentMapper.insert(apt);

        RecoveryWorkOrder wo = new RecoveryWorkOrder();
        wo.setWorkOrderNo(genNo("WO", "wo"));
        wo.setAppointmentId(apt.getId());
        wo.setUserId(userId);
        wo.setAppointmentTime(time);
        wo.setAddress(apt.getAddress());
        wo.setContactPerson(apt.getContactPerson());
        wo.setContactPhone(apt.getContactPhone());
        wo.setStatus("PENDING_ASSIGN");
        wo.setDeleted(0);
        wo.setRemark(req.getRemark());
        workOrderMapper.insert(wo);

        for (Long itemId : req.getItemIds()) {
            workOrderItemMapper.bind(wo.getId(), itemId);
            UserItem item = userItemMapper.selectById(itemId);
            item.setStatus("RESERVED");
            userItemMapper.updateById(item);
        }
        return wo;
    }

    /** 人工指派回收员与排定服务顺序（改派写入历史） */
    @Transactional(rollbackFor = Exception.class)
    public RecoveryWorkOrder assign(AssignReq req) {
        RecoveryWorkOrder wo = workOrderMapper.selectForUpdate(req.getOrderId());
        if (wo == null) throw new BizException("工单不存在");
        if (!List.of("PENDING_ASSIGN", "ASSIGNED").contains(wo.getStatus())) {
            throw new BizException("当前工单状态不允许分配：" + wo.getStatus());
        }
        SysUser courier = userMapper.selectById(req.getCourierUserId());
        if (courier == null) throw new BizException("回收员不存在");
        long dispatched = dispatchMapper.selectCount(new LambdaQueryWrapper<WorkOrderDispatch>()
                .eq(WorkOrderDispatch::getWorkOrderId, wo.getId()));

        WorkOrderDispatch d = new WorkOrderDispatch();
        d.setWorkOrderId(wo.getId());
        d.setCourierUserId(req.getCourierUserId());
        d.setRouteOrder(req.getRouteOrder() == null ? 1 : req.getRouteOrder());
        d.setAssignedBy(batchService.currentOperatorId());
        d.setStatus(dispatched > 0 ? "REASSIGNED" : "ASSIGNED");
        d.setAssignedAt(LocalDateTime.now());
        d.setRemark(req.getRemark());
        dispatchMapper.insert(d);

        wo.setCourierUserId(req.getCourierUserId());
        wo.setRouteOrder(d.getRouteOrder());
        wo.setStatus("ASSIGNED");
        workOrderMapper.updateById(wo);
        return wo;
    }

    @Transactional(rollbackFor = Exception.class)
    public RecoveryWorkOrder startService(Long orderId) {
        RecoveryWorkOrder wo = workOrderMapper.selectForUpdate(orderId);
        if (wo == null) throw new BizException("工单不存在");
        if (!"ASSIGNED".equals(wo.getStatus())) throw new BizException("只有已指派工单可以开始上门");
        wo.setStatus("IN_SERVICE");
        workOrderMapper.updateById(wo);
        return wo;
    }

    /** 上门完成：事务内写入实收记录、生成回收批次、写事件日志、更新旧物状态 */
    @Transactional(rollbackFor = Exception.class)
    public Batch complete(CompleteReq req) {
        RecoveryWorkOrder wo = workOrderMapper.selectForUpdate(req.getOrderId());
        if (wo == null) throw new BizException("工单不存在");
        if (!List.of("ASSIGNED", "IN_SERVICE").contains(wo.getStatus())) {
            throw new BizException("当前工单状态不允许完成上门：" + wo.getStatus());
        }
        if (req.getActualWeightKg() == null || req.getActualWeightKg().compareTo(BigDecimal.ZERO) <= 0
                || req.getActualQuantity() == null || req.getActualQuantity() <= 0) {
            throw new BizException("实收重量与件数必须大于 0");
        }
        if (wo.getCourierUserId() == null) throw new BizException("工单尚未指派回收员");
        if (batchMapper.selectCount(new LambdaQueryWrapper<Batch>()
                .eq(Batch::getWorkOrderId, wo.getId())) > 0) {
            throw new BizException("该工单已生成回收批次，禁止重复建批");
        }

        DoorstepService service = new DoorstepService();
        service.setWorkOrderId(wo.getId());
        service.setCourierUserId(wo.getCourierUserId());
        service.setActualWeightKg(req.getActualWeightKg());
        service.setActualQuantity(req.getActualQuantity());
        service.setPhotoUrl(req.getPhotoUrl());
        service.setRemark(req.getRemark());
        service.setCompletedAt(LocalDateTime.now());
        doorstepMapper.insert(service);

        Batch batch = new Batch();
        batch.setBatchNo(batchService.generateBatchNo("RK", "WO"));
        batch.setBatchType(1);
        batch.setOriginType(3);
        batch.setWorkOrderId(wo.getId());
        batch.setWeightKg(req.getActualWeightKg());
        batch.setQuantity(req.getActualQuantity());
        batch.setAvailableWeightKg(BigDecimal.ZERO);
        batch.setAvailableQuantity(0);
        batch.setLockedWeightKg(BigDecimal.ZERO);
        batch.setLockedQuantity(0);
        batch.setOriginWeightKg(req.getActualWeightKg());
        batch.setOriginQuantity(req.getActualQuantity());
        batch.setStatus(BatchStatus.CREATED.name());
        batch.setOperatorId(wo.getCourierUserId());
        batch.setRemark("上门回收工单 " + wo.getWorkOrderNo() + " 实收生成");
        batchMapper.insert(batch);

        batchService.recordEvent(batch, "CREATE", null, BatchStatus.CREATED.name(),
                "上门回收完成，由工单 " + wo.getWorkOrderNo() + " 自动生成批次",
                req.getActualWeightKg(), req.getActualQuantity(), wo.getWorkOrderNo());

        wo.setStatus("COMPLETED");
        wo.setCompletedAt(LocalDateTime.now());
        workOrderMapper.updateById(wo);

        dispatchMapper.update(null, new LambdaUpdateWrapper<WorkOrderDispatch>()
                .eq(WorkOrderDispatch::getWorkOrderId, wo.getId())
                .in(WorkOrderDispatch::getStatus, "ASSIGNED", "REASSIGNED")
                .set(WorkOrderDispatch::getStatus, "COMPLETED"));

        for (Long itemId : workOrderItemMapper.selectItemIds(wo.getId())) {
            UserItem item = userItemMapper.selectById(itemId);
            if (item != null) {
                item.setStatus("RECYCLED");
                userItemMapper.updateById(item);
            }
        }
        return batch;
    }

    @Transactional(rollbackFor = Exception.class)
    public ServiceReview review(ReviewReq req) {
        RecoveryWorkOrder wo = workOrderMapper.selectById(req.getOrderId());
        if (wo == null) throw new BizException("工单不存在");
        if (!"COMPLETED".equals(wo.getStatus())) throw new BizException("只有已完成的工单可以评价");
        if (req.getRating() == null || req.getRating() < 1 || req.getRating() > 5) {
            throw new BizException("评分必须为 1~5 星");
        }
        if (reviewMapper.selectCount(new LambdaQueryWrapper<ServiceReview>()
                .eq(ServiceReview::getWorkOrderId, wo.getId())) > 0) {
            throw new BizException("该工单已评价，不能重复评价");
        }
        ServiceReview r = new ServiceReview();
        r.setWorkOrderId(wo.getId());
        r.setCourierUserId(wo.getCourierUserId());
        r.setUserId(batchService.currentOperatorId());
        r.setRating(req.getRating());
        r.setComment(req.getComment());
        r.setCreatedAt(LocalDateTime.now());
        reviewMapper.insert(r);
        return r;
    }

    public List<RecoveryAppointment> listAppointments() {
        return appointmentMapper.selectList(new LambdaQueryWrapper<RecoveryAppointment>()
                .orderByDesc(RecoveryAppointment::getCreatedAt));
    }

    public List<RecoveryWorkOrder> listWorkOrders(String status, Long courierUserId) {
        return workOrderMapper.selectList(new LambdaQueryWrapper<RecoveryWorkOrder>()
                .eq(status != null && !status.isBlank(), RecoveryWorkOrder::getStatus, status)
                .eq(courierUserId != null, RecoveryWorkOrder::getCourierUserId, courierUserId)
                .orderByAsc(RecoveryWorkOrder::getRouteOrder)
                .orderByDesc(RecoveryWorkOrder::getCreatedAt));
    }

    public Map<String, Object> workOrderDetail(Long orderId) {
        RecoveryWorkOrder wo = workOrderMapper.selectById(orderId);
        if (wo == null) throw new BizException("工单不存在");
        List<WorkOrderDispatch> dispatches = dispatchMapper.selectList(
                new LambdaQueryWrapper<WorkOrderDispatch>()
                        .eq(WorkOrderDispatch::getWorkOrderId, orderId)
                        .orderByAsc(WorkOrderDispatch::getAssignedAt));
        DoorstepService service = doorstepMapper.selectOne(new LambdaQueryWrapper<DoorstepService>()
                .eq(DoorstepService::getWorkOrderId, orderId).last("LIMIT 1"));
        ServiceReview review = reviewMapper.selectOne(new LambdaQueryWrapper<ServiceReview>()
                .eq(ServiceReview::getWorkOrderId, orderId).last("LIMIT 1"));
        Batch batch = batchMapper.selectOne(new LambdaQueryWrapper<Batch>()
                .eq(Batch::getWorkOrderId, orderId).last("LIMIT 1"));
        return Map.of("workOrder", wo, "dispatches", dispatches,
                "service", service == null ? "" : service,
                "review", review == null ? "" : review,
                "batch", batch == null ? "" : batch,
                "itemIds", workOrderItemMapper.selectItemIds(orderId));
    }
}
