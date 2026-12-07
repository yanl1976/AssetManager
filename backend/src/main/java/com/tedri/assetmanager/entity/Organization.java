package com.tedri.assetmanager.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.tedri.assetmanager.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("organization")
public class Organization extends BaseEntity {
    private String name;
    private Long parentId;
    private Integer level;
    private String code;
    private String status;
    private String orgType;
    private String yzjDeptId;
}
