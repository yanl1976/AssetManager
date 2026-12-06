package com.tedri.assetmanager.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.tedri.assetmanager.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("stock_item")
public class StockItem extends BaseEntity {
    private String itemNo;
    private String name;
    private Long categoryId;
    private Long orgId;
    private String unit;
    private BigDecimal unitPrice;
    private Integer quantity;
    private Integer minStock;
    private Long supplierId;
    private String remark;
}
