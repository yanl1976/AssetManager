package com.tedri.assetmanager.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tedri.assetmanager.common.BusinessException;
import com.tedri.assetmanager.common.ErrorCode;
import com.tedri.assetmanager.common.Result;
import com.tedri.assetmanager.config.AppProperties;
import com.tedri.assetmanager.dto.Requests;
import com.tedri.assetmanager.entity.SysRole;
import com.tedri.assetmanager.entity.SysUser;
import com.tedri.assetmanager.entity.SystemConfig;
import com.tedri.assetmanager.entity.SystemLog;
import com.tedri.assetmanager.entity.SystemSetting;
import com.tedri.assetmanager.mapper.SysRoleMapper;
import com.tedri.assetmanager.mapper.SysUserMapper;
import com.tedri.assetmanager.mapper.SystemConfigMapper;
import com.tedri.assetmanager.mapper.SystemLogMapper;
import com.tedri.assetmanager.mapper.SystemSettingMapper;
import com.tedri.assetmanager.security.SecurityUtils;
import com.tedri.assetmanager.service.BackupService;
import com.tedri.assetmanager.service.OperationService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/system")
public class SystemController {
    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SystemLogMapper logMapper;
    private final SystemConfigMapper configMapper;
    private final SystemSettingMapper settingMapper;
    private final PasswordEncoder passwordEncoder;
    private final BackupService backupService;
    private final OperationService operationService;
    private final JdbcTemplate jdbcTemplate;
    private final AppProperties properties;

    public SystemController(SysUserMapper userMapper, SysRoleMapper roleMapper, SystemLogMapper logMapper,
                            SystemConfigMapper configMapper, SystemSettingMapper settingMapper,
                            PasswordEncoder passwordEncoder, BackupService backupService,
                            OperationService operationService, JdbcTemplate jdbcTemplate, AppProperties properties) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.logMapper = logMapper;
        this.configMapper = configMapper;
        this.settingMapper = settingMapper;
        this.passwordEncoder = passwordEncoder;
        this.backupService = backupService;
        this.operationService = operationService;
        this.jdbcTemplate = jdbcTemplate;
        this.properties = properties;
    }

    @PostMapping("/init")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Map<String, Object>> init(@RequestBody Requests.SystemInitRequest request) {
        var current = SecurityUtils.currentUser();
        SysUser admin = current == null ? null : userMapper.selectById(current.getUserId());
        if (admin == null || !passwordEncoder.matches(request.getPassword(), admin.getPassword())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "管理员密码错误");
        }
        Map<String, String> allowed = new LinkedHashMap<>();
        allowed.put("assets", "asset");
        allowed.put("transactions", "asset_transaction");
        allowed.put("repairs", "asset_repair");
        allowed.put("scrap", "scrap_application");
        allowed.put("exchange", "tool_exchange");
        allowed.put("stock", "stock_item");
        allowed.put("stock_records", "stock_record");
        allowed.put("persons", "person");
        allowed.put("organizations", "organization");
        Set<String> items = request.getItems() == null ? Set.of() : new LinkedHashSet<>(request.getItems());
        if (items.contains("all")) items = allowed.keySet();
        List<String> cleared = new java.util.ArrayList<>();
        for (String item : items) {
            String table = allowed.get(item);
            if (table == null) continue;
            if ("asset_transaction".equals(table)) {
                operationService.voidAllTransactions();
            } else {
                jdbcTemplate.update("DELETE FROM " + table);
            }
            cleared.add(item);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("cleared", cleared);
        return Result.ok(data);
    }

    @GetMapping("/version")
    public Result<Map<String, String>> version() {
        Map<String, String> data = new LinkedHashMap<>();
        data.put("version", properties.getVersion());
        data.put("product", "AssetManager");
        return Result.ok(data);
    }

    @GetMapping("/info")
    public Result<Map<String, String>> info() {
        Map<String, String> data = new LinkedHashMap<>();
        data.put("systemName", properties.getSystemName());
        data.put("version", properties.getVersion());
        data.put("uploadHostDir", properties.getUploadHostDir());
        data.put("backupHostDir", properties.getBackupHostDir());
        return Result.ok(data);
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<List<SysUser>> users() {
        return Result.ok(userMapper.selectList(new LambdaQueryWrapper<SysUser>().orderByAsc(SysUser::getId)));
    }

    @PostMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Long> createUser(@RequestBody SysUser user) {
        if (user.getPassword() == null || user.getPassword().isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "初始密码不能为空");
        }
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        user.setId(null);
        userMapper.insert(user);
        return Result.ok(user.getId());
    }

    @PutMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> updateUser(@PathVariable Long id, @RequestBody SysUser user) {
        SysUser existing = userMapper.selectById(id);
        if (existing == null) throw new BusinessException(ErrorCode.NOT_FOUND);
        if (user.getPassword() != null && !user.getPassword().isBlank()) {
            user.setPassword(passwordEncoder.encode(user.getPassword()));
        } else {
            user.setPassword(existing.getPassword());
        }
        user.setId(id);
        userMapper.updateById(user);
        return Result.ok();
    }

    @DeleteMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> deleteUser(@PathVariable Long id) {
        userMapper.deleteById(id);
        return Result.ok();
    }

    @GetMapping("/roles")
    public Result<List<SysRole>> roles() {
        return Result.ok(roleMapper.selectList(null));
    }

    @GetMapping("/logs")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<IPage<SystemLog>> logs(@RequestParam(defaultValue = "1") long current,
                                         @RequestParam(defaultValue = "20") long size,
                                         @RequestParam(required = false) String keyword) {
        LambdaQueryWrapper<SystemLog> wrapper = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w.like(SystemLog::getUsername, keyword)
                    .or().like(SystemLog::getAction, keyword)
                    .or().like(SystemLog::getTargetName, keyword)
                    .or().like(SystemLog::getDetail, keyword));
        }
        wrapper.orderByDesc(SystemLog::getId);
        return Result.ok(logMapper.selectPage(new Page<>(current, size), wrapper));
    }

    @DeleteMapping("/logs")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> clearLogs() {
        logMapper.delete(new LambdaQueryWrapper<>());
        return Result.ok();
    }

    @GetMapping("/configs")
    public Result<List<SystemConfig>> configs() {
        return Result.ok(configMapper.selectList(null));
    }

    @PutMapping("/configs")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> saveConfig(@RequestBody SystemConfig config) {
        if (config.getConfigKey() == null || config.getConfigKey().isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "配置键不能为空");
        }
        SystemConfig existing = configMapper.selectOne(new LambdaQueryWrapper<SystemConfig>()
                .eq(SystemConfig::getConfigKey, config.getConfigKey()).last("LIMIT 1"));
        if (existing == null) {
            configMapper.insert(config);
        } else {
            config.setId(existing.getId());
            configMapper.updateById(config);
        }
        return Result.ok();
    }

    @GetMapping("/settings")
    public Result<List<SystemSetting>> settings() {
        return Result.ok(settingMapper.selectList(null));
    }

    @PutMapping("/settings")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> saveSetting(@RequestBody SystemSetting setting) {
        if (setting.getSettingKey() == null || setting.getSettingKey().isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "设置键不能为空");
        }
        SystemSetting existing = settingMapper.selectOne(new LambdaQueryWrapper<SystemSetting>()
                .eq(SystemSetting::getSettingKey, setting.getSettingKey()).last("LIMIT 1"));
        if (existing == null) {
            settingMapper.insert(setting);
        } else {
            setting.setId(existing.getId());
            settingMapper.updateById(setting);
        }
        return Result.ok();
    }

    @GetMapping("/backups")
    public Result<List<Map<String, Object>>> backups() throws IOException {
        return Result.ok(backupService.list());
    }

    @PostMapping("/backups")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Map<String, Object>> createBackup() throws IOException {
        return Result.ok(backupService.create());
    }

    @GetMapping("/backups/download")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> downloadBackup(@RequestParam String fileName) throws IOException {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .body(backupService.download(fileName));
    }

    @PostMapping("/backups/restore")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Map<String, Object>> restoreBackup(@RequestParam String fileName) throws IOException {
        return Result.ok(backupService.restore(fileName));
    }

    @DeleteMapping("/backups")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> deleteBackup(@RequestParam String fileName) throws IOException {
        backupService.delete(fileName);
        return Result.ok();
    }

    @GetMapping("/backup-schedule")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Map<String, Object>> backupSchedule() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("enabled", settingValue("backup_schedule_enabled", "false"));
        data.put("time", settingValue("backup_schedule_time", "02:00"));
        return Result.ok(data);
    }

    @PutMapping("/backup-schedule")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> saveBackupSchedule(@RequestBody Map<String, Object> body) {
        saveSettingValue("backup_schedule_enabled", String.valueOf(body.getOrDefault("enabled", false)));
        saveSettingValue("backup_schedule_time", String.valueOf(body.getOrDefault("time", "02:00")));
        return Result.ok();
    }

    private String settingValue(String key, String defaultValue) {
        SystemSetting setting = settingMapper.selectOne(new LambdaQueryWrapper<SystemSetting>()
                .eq(SystemSetting::getSettingKey, key).last("LIMIT 1"));
        return setting == null || setting.getSettingValue() == null ? defaultValue : setting.getSettingValue();
    }

    private void saveSettingValue(String key, String value) {
        SystemSetting setting = settingMapper.selectOne(new LambdaQueryWrapper<SystemSetting>()
                .eq(SystemSetting::getSettingKey, key).last("LIMIT 1"));
        if (setting == null) {
            setting = new SystemSetting();
            setting.setSettingKey(key);
            setting.setSettingValue(value);
            settingMapper.insert(setting);
        } else {
            setting.setSettingValue(value);
            settingMapper.updateById(setting);
        }
    }
}
