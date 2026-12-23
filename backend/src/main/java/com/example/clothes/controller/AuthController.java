package com.example.clothes.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.clothes.common.BizException;
import com.example.clothes.common.Result;
import com.example.clothes.config.JwtUtils;
import com.example.clothes.domain.SysRole;
import com.example.clothes.domain.SysUser;
import com.example.clothes.domain.SysUserRole;
import com.example.clothes.mapper.SysRoleMapper;
import com.example.clothes.mapper.SysUserMapper;
import com.example.clothes.mapper.SysUserRoleMapper;
import com.example.clothes.service.UserService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMapper roleMapper;
    private final BCryptPasswordEncoder encoder;
    private final JwtUtils jwtUtils;
    private final UserService userService;

    @Data
    public static class LoginReq {
        private String username;
        private String password;
    }

    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestBody LoginReq req) {
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, req.getUsername())
                .eq(SysUser::getDeleted, 0)
                .last("LIMIT 1"));
        if (user == null || !encoder.matches(req.getPassword(), user.getPasswordHash())) {
            throw new BizException(401, "用户名或密码错误");
        }
        if (user.getStatus() != null && user.getStatus() == 0) {
            throw new BizException(403, "账号已停用");
        }
        List<String> roles = userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                        .eq(SysUserRole::getUserId, user.getId()))
                .stream().map(SysUserRole::getRoleId)
                .map(roleMapper::selectById)
                .map(SysRole::getRoleCode)
                .toList();
        user.setLastLoginAt(java.time.LocalDateTime.now());
        userMapper.updateById(user);
        String token = jwtUtils.generate(user.getId(), user.getUsername(), roles);
        user.setPasswordHash(null);
        return Result.ok(Map.of("token", token, "user", user, "roles", roles));
    }

    /** C 端用户自助注册，注册后直接签发 JWT */
    @PostMapping("/register")
    public Result<Map<String, Object>> register(@RequestBody UserService.RegisterReq req) {
        SysUser user = userService.register(req);
        List<String> roles = List.of("USER");
        String token = jwtUtils.generate(user.getId(), user.getUsername(), roles);
        return Result.ok(Map.of("token", token, "user", user, "roles", roles));
    }

    /** 当前登录用户资料 */
    @GetMapping("/me")
    public Result<Map<String, Object>> me() {
        String username = (String) org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication().getPrincipal();
        SysUser u = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username).last("LIMIT 1"));
        if (u == null) throw new BizException(401, "登录状态失效");
        return Result.ok(userService.userDetail(u.getId()));
    }
}
