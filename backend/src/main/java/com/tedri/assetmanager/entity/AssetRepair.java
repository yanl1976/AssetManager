package com.tedri.assetmanager.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.tedri.assetmanager.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("asset_repair")
public class AssetRepair extends BaseEntity {
    private Long assetId;
    private String repairType;
    private LocalDate repairDate;
    private BigDecimal repairCost;
    private String repairDesc;
    private String handler;
    private String repairMethod;
    private String repairVendor;
    private String repairResult;
    private String afterRepair;
    private LocalDate repairCompleteDate;
    private String repairResultDesc;
    private String attachments;
}
