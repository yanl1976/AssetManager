package com.tedri.assetmanager.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.baomidou.mybatisplus.annotation.TableName;
import com.tedri.assetmanager.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_user")
public class SysUser extends BaseEntity {
    private String username;
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password;
    private String name;
    @TableField("org_id")
    private Long orgId;
    private String role;
    private String status;
    @TableField("manage_org_ids")
    private String manageOrgIds;
    @TableField("manage_dept_ids")
    private String manageDeptIds;
    @TableField("manage_category_ids")
    private String manageCategoryIds;
    @TableField("manage_permissions")
    private String managePermissions;
    @TableField("manage_stock_categories")
    private String manageStockCategories;
}
