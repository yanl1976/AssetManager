package com.tedri.assetmanager.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.tedri.assetmanager.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("person")
public class Person extends BaseEntity {
    private String name;
    private Long orgId;
    private String dept;
    private String position;
    private String phone;
    private String email;
    private String status;
    private Long groupId;
    private String jobNumber;
    private String yzjOpenId;
    @TableField(exist = false)
    private String orgName;
}
