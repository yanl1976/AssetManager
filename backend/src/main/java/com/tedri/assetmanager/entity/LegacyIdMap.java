package com.tedri.assetmanager.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("legacy_id_map")
public class LegacyIdMap {
    private Long id;
    private String entityType;
    private Long legacyId;
    private Long newId;
    private LocalDateTime createdAt;
}
