package com.tedri.assetmanager.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.tedri.assetmanager.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("asset_status")
public class AssetStatus extends BaseEntity {
    private String name;
    private String code;
    private String description;
    private Integer sortOrder;
    private String status;
    private String color;
    private String colorBg;
    private String colorText;
}
