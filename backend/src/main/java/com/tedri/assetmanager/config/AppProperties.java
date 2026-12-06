package com.tedri.assetmanager.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app")
public class AppProperties {
    private String uploadDir;
    private String backupDir;
    private String uploadHostDir;
    private String backupHostDir;
    private String adminPassword;
    private String version = "1.0.0";
    private String systemName = "企业资产管理系统";
}
