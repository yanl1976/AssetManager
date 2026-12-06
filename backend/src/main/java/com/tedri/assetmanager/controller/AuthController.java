package com.tedri.assetmanager.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tedri.assetmanager.common.BusinessException;
import com.tedri.assetmanager.common.ErrorCode;
import com.tedri.assetmanager.common.Result;
import com.tedri.assetmanager.config.JwtTokenProvider;
import com.tedri.assetmanager.dto.Requests;
import com.tedri.assetmanager.entity.SysUser;
import com.tedri.assetmanager.entity.SystemLog;
import com.tedri.assetmanager.mapper.SysUserMapper;
import com.tedri.assetmanager.mapper.SystemLogMapper;
import com.tedri.assetmanager.security.LoginUser;
import com.tedri.assetmanager.security.SecurityUtils;
import com.tedri.assetmanager.security.UserDetailsServiceImpl;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final UserDetailsServiceImpl userDetailsService;
    private final SysUserMapper userMapper;
    private final SystemLogMapper logMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;

    public AuthController(UserDetailsServiceImpl userDetailsService, SysUserMapper userMapper,
                          SystemLogMapper logMapper, PasswordEncoder passwordEncoder,
                          JwtTokenProvider tokenProvider) {
        this.userDetailsService = userDetailsService;
        this.userMapper = userMapper;
        this.logMapper = logMapper;
        this.passwordEncoder = passwordEncoder;
        this.tokenProvider = tokenProvider;
    }

    @PostMapping("/login")
    public Result<Map<String, Object>> login(@Valid @RequestBody Requests.LoginRequest request,
                                             HttpServletRequest httpRequest) {
        LoginUser user;
        try {
            user = (LoginUser) userDetailsService.loadUserByUsername(request.getUsername());
        } catch (Exception ex) {
            writeLog(request.getUsername(), "LOGIN_FAIL", "用户不存在或查询失败", httpRequest.getRemoteAddr());
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        if (!passwordEncoder.matches(request.getPassword(), user.getPassword()) || !user.isEnabled()) {
            writeLog(request.getUsername(), "LOGIN_FAIL", "密码错误或账号停用", httpRequest.getRemoteAddr());
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        String token = tokenProvider.createToken(user.getUsername(), user.getUserId(), user.getRole(), user.getPermissions());
        writeLog(user.getUsername(), "LOGIN", "登录成功", httpRequest.getRemoteAddr());
        Map<String, Object> data = new HashMap<>();
        data.put("token", token);
        data.put("userId", String.valueOf(user.getUserId()));
        data.put("username", user.getUsername());
        data.put("name", user.getName());
        data.put("role", user.getRole());
        return Result.ok(data);
    }

    @GetMapping("/me")
    public Result<Map<String, Object>> me() {
        LoginUser user = SecurityUtils.currentUser();
        if (user == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        Map<String, Object> data = new HashMap<>();
        data.put("userId", String.valueOf(user.getUserId()));
        data.put("username", user.getUsername());
        data.put("name", user.getName());
        data.put("role", user.getRole());
        data.put("orgIds", user.getOrgIds());
        data.put("categoryIds", user.getCategoryIds());
        data.put("stockCategoryIds", user.getStockCategoryIds());
        data.put("permissions", user.getPermissions());
        return Result.ok(data);
    }

    @PostMapping("/change-password")
    public Result<Void> changePassword(@Valid @RequestBody Requests.PasswordRequest request) {
        LoginUser current = SecurityUtils.currentUser();
        if (current == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        SysUser user = userMapper.selectById(current.getUserId());
        if (user == null || !passwordEncoder.matches(request.getOldPassword(), user.getPassword())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "原密码不正确");
        }
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userMapper.updateById(user);
        return Result.ok();
    }

    private void writeLog(String username, String action, String detail, String ip) {
        SystemLog log = new SystemLog();
        log.setUsername(username);
        log.setUserType("user");
        log.setAction(action);
        log.setDetail(detail);
        log.setIpAddress(ip);
        logMapper.insert(log);
    }
}
