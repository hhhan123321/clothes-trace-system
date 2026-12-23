package com.example.clothes.controller;

import com.example.clothes.common.Result;
import com.example.clothes.domain.SysPermission;
import com.example.clothes.domain.SysRole;
import com.example.clothes.domain.SysUser;
import com.example.clothes.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** 用户管理、批量导入导出与管理员权限分级 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping("/users")
    public Result<List<SysUser>> list(@RequestParam(required = false) String keyword,
                                      @RequestParam(required = false) Integer status) {
        List<SysUser> users = userService.listUsers(keyword, status);
        users.forEach(u -> u.setPasswordHash(null));
        return Result.ok(users);
    }

    @GetMapping("/users/{id}")
    public Result<Map<String, Object>> detail(@PathVariable Long id) {
        return Result.ok(userService.userDetail(id));
    }

    @PutMapping("/users/{id}/status")
    public Result<Void> updateStatus(@PathVariable Long id, @RequestParam Integer status) {
        userService.updateStatus(id, status);
        return Result.ok();
    }

    @PutMapping("/users/me/profile")
    public Result<Map<String, Object>> updateProfile(@RequestBody UserService.ProfileUpdateReq req) {
        String username = (String) org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication().getPrincipal();
        SysUser u = userService.currentUser(username);
        return Result.ok(userService.updateProfile(u.getId(), req));
    }

    @PostMapping("/users/import")
    public Result<Map<String, Object>> importUsers(@RequestBody List<UserService.UserImportRow> rows) {
        return Result.ok(userService.importUsers(rows));
    }

    @GetMapping(value = "/users/export", produces = "text/csv;charset=UTF-8")
    public String exportUsers() {
        return userService.exportUsersCsv();
    }

    @GetMapping("/permissions")
    public Result<List<SysPermission>> permissions() {
        return Result.ok(userService.listPermissions());
    }

    @GetMapping("/roles")
    public Result<List<SysRole>> roles() {
        return Result.ok(userService.listRoles());
    }

    @GetMapping("/roles/{id}/permissions")
    public Result<Map<String, Object>> rolePermissions(@PathVariable Long id) {
        return Result.ok(userService.rolePermissions(id));
    }

    @PutMapping("/roles/{id}/permissions")
    public Result<Void> assignPermissions(@PathVariable Long id, @RequestBody List<Long> permissionIds) {
        userService.assignPermissions(id, permissionIds);
        return Result.ok();
    }
}
