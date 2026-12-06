package com.tedri.assetmanager.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.tedri.assetmanager.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("depreciation_record")
public class DepreciationRecord extends BaseEntity {
    private Long assetId;
    private Integer depreciationYear;
    private Integer depreciationMonth;
    private BigDecimal originalValue;
    private BigDecimal depreciation;
    private BigDecimal accumulated;
    private BigDecimal netValue;
}
