package com.example.clothes.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.clothes.domain.SysRole;
import com.example.clothes.domain.SysUser;
import com.example.clothes.domain.SysUserRole;
import com.example.clothes.mapper.SysRoleMapper;
import com.example.clothes.mapper.SysUserMapper;
import com.example.clothes.mapper.SysUserRoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** 演示环境初始化：角色与用户由后端 BCrypt 加密写入，避免数据库存放明文密码 */
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final SysRoleMapper roleMapper;
    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final BCryptPasswordEncoder encoder;

    @Override
    public void run(String... args) {
        if (roleMapper.selectCount(null) == 0) {
            for (String[] r : new String[][]{
                    {"ADMIN", "系统管理员"}, {"POINT_STAFF", "回收点操作员"},
                    {"COURIER", "清运员"}, {"WAREHOUSE", "仓储管理员"},
                    {"SORTER", "分拣处理员"}, {"APPROVER", "捐赠审批员"},
                    {"ORG_USER", "受赠机构用户"}, {"AUDITOR", "审计查看者"}}) {
                SysRole role = new SysRole();
                role.setRoleCode(r[0]);
                role.setRoleName(r[1]);
                role.setStatus(1);
                roleMapper.insert(role);
            }
        }
        if (userMapper.selectCount(null) == 0) {
            Map<String, String> users = new LinkedHashMap<>();
            users.put("admin", "ADMIN");
            users.put("point01", "POINT_STAFF");
            users.put("warehouse", "WAREHOUSE");
            users.put("sorter", "SORTER");
            users.put("approver", "APPROVER");
            users.put("org01", "ORG_USER");
            users.put("auditor", "AUDITOR");
            for (Map.Entry<String, String> e : users.entrySet()) {
                SysUser u = new SysUser();
                u.setUsername(e.getKey());
                u.setPasswordHash(encoder.encode("123456"));
                u.setRealName(e.getKey() + "演示账号");
                u.setOrgType("ADMIN".equals(e.getValue()) || "AUDITOR".equals(e.getValue()) ? "ADMIN" : "ORG");
                u.setStatus(1);
                u.setDeleted(0);
                userMapper.insert(u);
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
    }
}
