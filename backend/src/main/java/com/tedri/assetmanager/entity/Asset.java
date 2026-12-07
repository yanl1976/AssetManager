package com.tedri.assetmanager.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.tedri.assetmanager.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("asset")
public class Asset extends BaseEntity {
    private String assetNo;
    private String name;
    private Long categoryId;
    private Long orgId;
    private String brand;
    private String model;
    private String serialNo;
    private String spec;
    private LocalDate purchaseDate;
    private BigDecimal purchasePrice;
    private Long supplierId;
    private BigDecimal originalValue;
    private BigDecimal residualValue;
    private BigDecimal netValue;
    private String depreciationMethod;
    private Integer depreciationMonths;
    private LocalDate depreciationStart;
    private BigDecimal currentDepreciation;
    private String status;
    private Long statusId;
    private String location;
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private String keeper;
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private Long keeperPersonId;
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private String dept;
    private String qrCode;
    private String barcode;
    private String remark;
    private String wearLevel;
    private Integer toolUsageCount;
    private LocalDate toolLastMaintain;
    private Integer toolMaintenanceCycle;
    private Integer isTool;
    private String batchNumber;
    private LocalDate warrantyEndDate;
    private String fixedAssetNumber;
    private LocalDate registerDate;
    private String configParams;
    private String accessories;
    private String customFields;
}
