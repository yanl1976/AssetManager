package com.tedri.assetmanager.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.tedri.assetmanager.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("tool_exchange")
public class ToolExchange extends BaseEntity {
    private Long oldAssetId;
    private Long newAssetId;
    private String oldAssetIds;
    private String newItemIds;
    private String applicant;
    private LocalDate applyDate;
    private String reason;
    private String oldWearLevel;
    private String status;
    private String reviewer;
    private LocalDate reviewDate;
    private String reviewRemark;
    private Long newItemId;
    private String newItemName;
}
