package com.tedri.assetmanager.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.tedri.assetmanager.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("stock_category")
public class StockCategory extends BaseEntity {
    private String name;
    private String code;
    private Long parentId;
    private Long orgId;
    private String managerIds;
}
