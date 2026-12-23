package com.example.clothes.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.clothes.common.BizException;
import com.example.clothes.domain.*;
import com.example.clothes.mapper.*;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 用户全生命周期与管理员分级权限服务 */
@Service
@RequiredArgsConstructor
public class UserService {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysPermissionMapper permissionMapper;
    private final SysRolePermissionMapper rolePermissionMapper;
    private final UserProfileMapper profileMapper;
    private final BCryptPasswordEncoder encoder;

    @Data
    public static class RegisterReq {
        private String username;
        private String password;
        private String realName;
        private String phone;
        private String email;
        private String defaultAddress;
    }

    @Data
    public static class ProfileUpdateReq {
        private String realName;
        private String phone;
        private String email;
        private String avatarUrl;
        private String defaultAddress;
        private String contactPerson;
        private String contactPhone;
    }

    @Data
    public static class UserImportRow {
        private String username;
        private String password;
        private String realName;
        private String phone;
        private String email;
        private String roleCode;
    }

    @Transactional(rollbackFor = Exception.class)
    public SysUser register(RegisterReq req) {
        if (req.getUsername() == null || req.getUsername().isBlank()
                || req.getPassword() == null || req.getPassword().length() < 6
                || req.getRealName() == null || req.getRealName().isBlank()) {
            throw new BizException("用户名、姓名必填，密码长度不少于 6 位");
        }
        if (userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, req.getUsername())) > 0) {
            throw new BizException("用户名已存在");
        }
        SysUser user = new SysUser();
        user.setUsername(req.getUsername().trim());
        user.setPasswordHash(encoder.encode(req.getPassword()));
        user.setRealName(req.getRealName().trim());
        user.setPhone(req.getPhone());
        user.setEmail(req.getEmail());
        user.setOrgType("USER");
        user.setStatus(1);
        user.setDeleted(0);
        user.setLastLoginAt(LocalDateTime.now());
        userMapper.insert(user);

        UserProfile profile = new UserProfile();
        profile.setUserId(user.getId());
        profile.setDefaultAddress(req.getDefaultAddress());
        profile.setContactPerson(req.getRealName());
        profile.setContactPhone(req.getPhone());
        profile.setVerified(0);
        profileMapper.insert(profile);

        SysRole role = roleMapper.selectOne(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getRoleCode, "USER").last("LIMIT 1"));
        if (role != null) {
            SysUserRole ur = new SysUserRole();
            ur.setUserId(user.getId());
            ur.setRoleId(role.getId());
            userRoleMapper.insert(ur);
        }
        user.setPasswordHash(null);
        return user;
    }

    public SysUser currentUser(String username) {
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username).last("LIMIT 1"));
        if (user == null) throw new BizException(401, "登录状态失效");
        user.setPasswordHash(null);
        return user;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updateProfile(Long userId, ProfileUpdateReq req) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) throw new BizException("用户不存在");
        if (req.getRealName() != null && !req.getRealName().isBlank()) user.setRealName(req.getRealName());
        if (req.getPhone() != null) user.setPhone(req.getPhone());
        if (req.getEmail() != null) user.setEmail(req.getEmail());
        userMapper.updateById(user);

        UserProfile profile = profileMapper.selectById(userId);
        boolean exists = profile != null;
        if (!exists) {
            profile = new UserProfile();
            profile.setUserId(userId);
            profile.setVerified(0);
        }
        if (req.getAvatarUrl() != null) profile.setAvatarUrl(req.getAvatarUrl());
        if (req.getDefaultAddress() != null) profile.setDefaultAddress(req.getDefaultAddress());
        if (req.getContactPerson() != null) profile.setContactPerson(req.getContactPerson());
        if (req.getContactPhone() != null) profile.setContactPhone(req.getContactPhone());
        if (!exists) {
            profileMapper.insert(profile);
        } else {
            profileMapper.updateById(profile);
        }
        user.setPasswordHash(null);
        return Map.of("user", user, "profile", profile);
    }

    public List<SysUser> listUsers(String keyword, Integer status) {
        return userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .eq(status != null, SysUser::getStatus, status)
                .and(keyword != null && !keyword.isBlank(),
                        q -> q.like(SysUser::getUsername, keyword)
                                .or().like(SysUser::getRealName, keyword)
                                .or().like(SysUser::getPhone, keyword))
                .orderByDesc(SysUser::getCreatedAt));
    }

    public Map<String, Object> userDetail(Long id) {
        SysUser user = userMapper.selectById(id);
        if (user == null) throw new BizException("用户不存在");
        user.setPasswordHash(null);
        List<String> roles = userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                        .eq(SysUserRole::getUserId, id)).stream()
                .map(SysUserRole::getRoleId).map(roleMapper::selectById)
                .filter(java.util.Objects::nonNull).map(SysRole::getRoleCode).toList();
        return Map.of("user", user, "profile", profileMapper.selectById(id), "roles", roles);
    }

    public void updateStatus(Long id, Integer status) {
        SysUser user = userMapper.selectById(id);
        if (user == null) throw new BizException("用户不存在");
        if (status == null || (status != 0 && status != 1)) throw new BizException("状态只能为 0 或 1");
        user.setStatus(status);
        userMapper.updateById(user);
    }

    /** 批量导入用户：用户名重复或字段缺失的行记录为失败，不中断整批导入 */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> importUsers(List<UserImportRow> rows) {
        if (rows == null || rows.isEmpty()) throw new BizException("导入数据为空");
        int ok = 0;
        List<String> errors = new ArrayList<>();
        int line = 1;
        for (UserImportRow r : rows) {
            line++;
            if (r.getUsername() == null || r.getUsername().isBlank()
                    || r.getRealName() == null || r.getRealName().isBlank()
                    || r.getPassword() == null || r.getPassword().length() < 6) {
                errors.add("第 " + line + " 行：用户名/姓名必填且密码不少于 6 位");
                continue;
            }
            if (userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                    .eq(SysUser::getUsername, r.getUsername())) > 0) {
                errors.add("第 " + line + " 行：用户名 " + r.getUsername() + " 已存在");
                continue;
            }
            SysUser u = new SysUser();
            u.setUsername(r.getUsername().trim());
            u.setPasswordHash(encoder.encode(r.getPassword()));
            u.setRealName(r.getRealName().trim());
            u.setPhone(r.getPhone());
            u.setEmail(r.getEmail());
            u.setOrgType("USER");
            u.setStatus(1);
            u.setDeleted(0);
            userMapper.insert(u);
            UserProfile p = new UserProfile();
            p.setUserId(u.getId());
            p.setVerified(0);
            profileMapper.insert(p);
            SysRole role = roleMapper.selectOne(new LambdaQueryWrapper<SysRole>()
                    .eq(SysRole::getRoleCode, r.getRoleCode() == null ? "USER" : r.getRoleCode())
                    .last("LIMIT 1"));
            if (role != null) {
                SysUserRole ur = new SysUserRole();
                ur.setUserId(u.getId());
                ur.setRoleId(role.getId());
                userRoleMapper.insert(ur);
            }
            ok++;
        }
        return Map.of("success", ok, "failed", errors.size(), "errors", errors);
    }

    /** 导出 CSV（带 UTF-8 BOM，Excel 可直接打开） */
    public String exportUsersCsv() {
        StringBuilder sb = new StringBuilder("\ufeff用户名,姓名,手机号,邮箱,数据权限归属,状态,注册时间\n");
        for (SysUser u : listUsers(null, null)) {
            sb.append(csv(u.getUsername())).append(',').append(csv(u.getRealName())).append(',')
                    .append(csv(u.getPhone())).append(',').append(csv(u.getEmail())).append(',')
                    .append(csv(u.getOrgType())).append(',')
                    .append(u.getStatus() != null && u.getStatus() == 1 ? "启用" : "停用").append(',')
                    .append(u.getCreatedAt()).append('\n');
        }
        return sb.toString();
    }

    private String csv(String s) {
        if (s == null) return "";
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    public List<SysPermission> listPermissions() {
        return permissionMapper.selectList(new LambdaQueryWrapper<SysPermission>()
                .orderByAsc(SysPermission::getSortOrder));
    }

    public List<SysRole> listRoles() {
        return roleMapper.selectList(new LambdaQueryWrapper<SysRole>().orderByAsc(SysRole::getId));
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> rolePermissions(Long roleId) {
        return Map.of("roleId", roleId, "permissionIds", rolePermissionMapper.selectPermissionIds(roleId));
    }

    @Transactional(rollbackFor = Exception.class)
    public void assignPermissions(Long roleId, List<Long> permissionIds) {
        if (roleMapper.selectById(roleId) == null) throw new BizException("角色不存在");
        rolePermissionMapper.clearByRole(roleId);
        if (permissionIds != null) {
            for (Long pid : permissionIds) rolePermissionMapper.bind(roleId, pid);
        }
    }
}
