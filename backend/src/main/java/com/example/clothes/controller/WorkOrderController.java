package com.example.clothes.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.clothes.common.Result;
import com.example.clothes.domain.Batch;
import com.example.clothes.domain.RecoveryAppointment;
import com.example.clothes.domain.RecoveryWorkOrder;
import com.example.clothes.domain.ServiceReview;
import com.example.clothes.domain.SysRole;
import com.example.clothes.domain.SysUser;
import com.example.clothes.domain.SysUserRole;
import com.example.clothes.domain.WorkOrderDispatch;
import com.example.clothes.domain.DoorstepService;
import com.example.clothes.mapper.SysRoleMapper;
import com.example.clothes.mapper.SysUserMapper;
import com.example.clothes.mapper.SysUserRoleMapper;
import com.example.clothes.service.WorkOrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** 回收预约、工单、人工分配、上门回收与评价 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class WorkOrderController {

    private final WorkOrderService workOrderService;
    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMapper roleMapper;

    @GetMapping("/appointments")
    public Result<List<RecoveryAppointment>> appointments() {
        return Result.ok(workOrderService.listAppointments());
    }

    @PostMapping("/appointments")
    public Result<RecoveryWorkOrder> createAppointment(@RequestBody WorkOrderService.AppointmentReq req) {
        return Result.ok(workOrderService.createAppointment(req));
    }

    @GetMapping("/work-orders")
    public Result<List<RecoveryWorkOrder>> list(@RequestParam(required = false) String status,
                                                @RequestParam(required = false) Long courierUserId) {
        return Result.ok(workOrderService.listWorkOrders(status, courierUserId));
    }

    @GetMapping("/work-orders/couriers")
    public Result<List<SysUser>> couriers() {
        SysRole role = roleMapper.selectOne(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getRoleCode, "COURIER").last("LIMIT 1"));
        if (role == null) return Result.ok(List.of());
        List<Long> ids = userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                        .eq(SysUserRole::getRoleId, role.getId())).stream()
                .map(SysUserRole::getUserId).toList();
        if (ids.isEmpty()) return Result.ok(List.of());
        List<SysUser> users = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .in(SysUser::getId, ids).eq(SysUser::getStatus, 1));
        users.forEach(u -> u.setPasswordHash(null));
        return Result.ok(users);
    }

    @GetMapping("/work-orders/{id}/detail")
    public Result<Map<String, Object>> detail(@PathVariable Long id) {
        return Result.ok(workOrderService.workOrderDetail(id));
    }

    @PostMapping("/work-orders/assign")
    public Result<RecoveryWorkOrder> assign(@RequestBody WorkOrderService.AssignReq req) {
        return Result.ok(workOrderService.assign(req));
    }

    @PostMapping("/work-orders/{id}/start")
    public Result<RecoveryWorkOrder> start(@PathVariable Long id) {
        return Result.ok(workOrderService.startService(id));
    }

    @PostMapping("/work-orders/{id}/complete")
    public Result<Batch> complete(@PathVariable Long id, @RequestBody WorkOrderService.CompleteReq req) {
        req.setOrderId(id);
        return Result.ok(workOrderService.complete(req));
    }

    @PostMapping("/work-orders/{id}/review")
    public Result<ServiceReview> review(@PathVariable Long id, @RequestBody WorkOrderService.ReviewReq req) {
        req.setOrderId(id);
        return Result.ok(workOrderService.review(req));
    }
}
