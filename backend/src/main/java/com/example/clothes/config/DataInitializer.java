package com.example.clothes.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.clothes.domain.SysPermission;
import com.example.clothes.domain.SysRole;
import com.example.clothes.domain.SysUser;
import com.example.clothes.domain.SysUserRole;
import com.example.clothes.domain.UserProfile;
import com.example.clothes.mapper.SysPermissionMapper;
import com.example.clothes.mapper.SysRoleMapper;
import com.example.clothes.mapper.SysRolePermissionMapper;
import com.example.clothes.mapper.SysUserMapper;
import com.example.clothes.mapper.SysUserRoleMapper;
import com.example.clothes.mapper.UserProfileMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 演示环境初始化：角色、三级权限、用户由后端 BCrypt 加密写入，避免数据库存放明文密码 */
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final SysRoleMapper roleMapper;
    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysPermissionMapper permissionMapper;
    private final SysRolePermissionMapper rolePermissionMapper;
    private final UserProfileMapper profileMapper;
    private final BCryptPasswordEncoder encoder;

    private static final String DEMO_PASSWORD = "123456";

    @Override
    public void run(String... args) {
        initRoles();
        initPermissions();
        initUsers();
        grantPermissions();
    }

    private void initRoles() {
        String[][] roles = {
                {"ADMIN", "系统管理员"}, {"POINT_STAFF", "回收点操作员"},
                {"COURIER", "回收员"}, {"WAREHOUSE", "仓储管理员"},
                {"SORTER", "分拣处理员"}, {"APPROVER", "捐赠审批员"},
                {"ORG_USER", "受赠机构用户"}, {"AUDITOR", "审计查看者"},
                {"USER", "注册用户"}, {"CONTENT_OPS", "内容运营员"}
        };
        for (String[] r : roles) {
            if (roleMapper.selectCount(new LambdaQueryWrapper<SysRole>()
                    .eq(SysRole::getRoleCode, r[0])) == 0) {
                SysRole role = new SysRole();
                role.setRoleCode(r[0]);
                role.setRoleName(r[1]);
                role.setStatus(1);
                roleMapper.insert(role);
            }
        }
    }

    private void initPermissions() {
        if (permissionMapper.selectCount(null) > 0) return;
        String[][] perms = {
                {"MENU:BATCH", "批次与作业", "MENU", "", "/batch", "1"},
                {"BTN:BATCH:SPLIT", "分拣拆批", "BUTTON", "MENU:BATCH", "", "2"},
                {"BTN:BATCH:STERILIZE", "清洗消杀", "BUTTON", "MENU:BATCH", "", "3"},
                {"MENU:TRACE", "批次溯源", "MENU", "", "/trace", "4"},
                {"MENU:DONATION", "捐赠管理", "MENU", "", "/donation", "5"},
                {"MENU:USERS", "用户与权限", "MENU", "", "/users", "6"},
                {"API:USER:IMPORT", "用户批量导入", "API", "MENU:USERS", "/api/users/import", "7"},
                {"API:USER:EXPORT", "用户批量导出", "API", "MENU:USERS", "/api/users/export", "8"},
                {"API:PERM:GRANT", "角色权限分配", "API", "MENU:USERS", "/api/roles/*/permissions", "9"},
                {"MENU:ITEMS", "旧物信息管理", "MENU", "", "/items", "10"},
                {"MENU:APPOINTMENT", "回收预约与工单", "MENU", "", "/orders", "11"},
                {"BTN:ORDER:ASSIGN", "人工分配回收员", "BUTTON", "MENU:APPOINTMENT", "", "12"},
                {"BTN:ORDER:COMPLETE", "上门实收建批", "BUTTON", "MENU:APPOINTMENT", "", "13"},
                {"MENU:NEWS", "环保资讯", "MENU", "", "/content", "14"},
                {"MENU:FORUM", "旧物改造论坛", "MENU", "", "/content", "15"}
        };
        Map<String, Long> ids = new LinkedHashMap<>();
        for (String[] p : perms) {
            SysPermission perm = new SysPermission();
            perm.setPermCode(p[0]);
            perm.setPermName(p[1]);
            perm.setPermType(p[2]);
            perm.setParentId(p[3].isEmpty() ? null : ids.get(p[3]));
            perm.setPath(p[4]);
            perm.setSortOrder(Integer.parseInt(p[5]));
            perm.setStatus(1);
            permissionMapper.insert(perm);
            ids.put(p[0], perm.getId());
        }
    }

    private void initUsers() {
        Map<String, String> users = new LinkedHashMap<>();
        users.put("admin", "ADMIN");
        users.put("point01", "POINT_STAFF");
        users.put("courier01", "COURIER");
        users.put("warehouse", "WAREHOUSE");
        users.put("sorter", "SORTER");
        users.put("approver", "APPROVER");
        users.put("org01", "ORG_USER");
        users.put("auditor", "AUDITOR");
        users.put("user01", "USER");
        users.put("ops01", "CONTENT_OPS");
        for (Map.Entry<String, String> e : users.entrySet()) {
            if (userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                    .eq(SysUser::getUsername, e.getKey())) > 0) continue;
            SysUser u = new SysUser();
            u.setUsername(e.getKey());
            u.setPasswordHash(encoder.encode(DEMO_PASSWORD));
            u.setRealName(e.getKey() + "演示账号");
            u.setPhone("1380000" + String.format("%04d", e.getKey().hashCode() & 0xffff));
            u.setOrgType("ADMIN".equals(e.getValue()) || "AUDITOR".equals(e.getValue())
                    ? "ADMIN" : ("USER".equals(e.getValue()) ? "USER" : "ORG"));
            u.setStatus(1);
            u.setDeleted(0);
            userMapper.insert(u);

            if ("user01".equals(e.getKey())) {
                u.setOrgType("USER");
                userMapper.updateById(u);
                UserProfile p = new UserProfile();
                p.setUserId(u.getId());
                p.setDefaultAddress("高新区阳光路 12 号 3 栋 501");
                p.setContactPerson("user01演示账号");
                p.setContactPhone(u.getPhone());
                p.setVerified(1);
                profileMapper.insert(p);
            }
            SysRole role = roleMapper.selectOne(new LambdaQueryWrapper<SysRole>()
                    .eq(SysRole::getRoleCode, e.getValue()).last("LIMIT 1"));
            if (role != null) {
                SysUserRole ur = new SysUserRole();
                ur.setUserId(u.getId());
                ur.setRoleId(role.getId());
                userRoleMapper.insert(ur);
            }
        }
    }

    private void grantPermissions() {
        if (rolePermissionMapper.selectCount(null) > 0) return;
        List<SysPermission> all = permissionMapper.selectList(null);
        SysRole admin = roleMapper.selectOne(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getRoleCode, "ADMIN").last("LIMIT 1"));
        if (admin != null) {
            for (SysPermission p : all) rolePermissionMapper.bind(admin.getId(), p.getId());
        }
        Map<String, List<String>> grants = Map.of(
                "COURIER", List.of("MENU:APPOINTMENT", "BTN:ORDER:COMPLETE"),
                "USER", List.of("MENU:ITEMS", "MENU:APPOINTMENT", "MENU:NEWS", "MENU:FORUM"),
                "CONTENT_OPS", List.of("MENU:NEWS", "MENU:FORUM"),
                "AUDITOR", List.of("MENU:BATCH", "MENU:TRACE", "MENU:DONATION", "MENU:USERS")
        );
        grants.forEach((code, codes) -> {
            SysRole role = roleMapper.selectOne(new LambdaQueryWrapper<SysRole>()
                    .eq(SysRole::getRoleCode, code).last("LIMIT 1"));
            if (role == null) return;
            for (SysPermission p : all) {
                if (codes.contains(p.getPermCode())) rolePermissionMapper.bind(role.getId(), p.getId());
            }
        });
    }
}
