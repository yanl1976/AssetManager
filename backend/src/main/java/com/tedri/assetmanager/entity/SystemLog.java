package com.tedri.assetmanager.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.tedri.assetmanager.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("system_log")
public class SystemLog extends BaseEntity {
    private String username;
    private String userType;
    private String action;
    private String targetType;
    private String targetName;
    private String detail;
    private String ipAddress;
}
