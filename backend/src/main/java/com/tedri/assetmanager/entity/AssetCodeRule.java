package com.tedri.assetmanager.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.tedri.assetmanager.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("asset_code_rule")
public class AssetCodeRule extends BaseEntity {
    private Long categoryId;
    private String categoryName;
    private String prefixCode;
    private String description;
    private Integer sortOrder;
    private String status;
}
