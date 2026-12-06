package com.tedri.assetmanager.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tedri.assetmanager.entity.SystemSetting;
import com.tedri.assetmanager.mapper.SystemSettingMapper;
import com.tedri.assetmanager.service.BackupService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalTime;

@Component
public class BackupScheduler {
    private static final Logger log = LoggerFactory.getLogger(BackupScheduler.class);
    private final SystemSettingMapper settingMapper;
    private final BackupService backupService;

    public BackupScheduler(SystemSettingMapper settingMapper, BackupService backupService) {
        this.settingMapper = settingMapper;
        this.backupService = backupService;
    }

    @Scheduled(cron = "0 * * * * *")
    public void run() {
        if (!"true".equalsIgnoreCase(value("backup_schedule_enabled", "false"))) return;
        String time = value("backup_schedule_time", "02:00");
        try {
            LocalTime target = LocalTime.parse(time);
            LocalTime now = LocalTime.now().withSecond(0).withNano(0);
            if (!target.equals(now)) return;
            backupService.create();
            log.info("scheduled backup created at {}", now);
        } catch (Exception ex) {
            log.error("scheduled backup failed", ex);
        }
    }

    private String value(String key, String defaultValue) {
        SystemSetting setting = settingMapper.selectOne(new LambdaQueryWrapper<SystemSetting>()
                .eq(SystemSetting::getSettingKey, key).last("LIMIT 1"));
        return setting == null || setting.getSettingValue() == null ? defaultValue : setting.getSettingValue();
    }
}
