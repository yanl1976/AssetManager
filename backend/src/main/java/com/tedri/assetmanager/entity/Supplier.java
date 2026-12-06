package com.tedri.assetmanager.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.tedri.assetmanager.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("supplier")
public class Supplier extends BaseEntity {
    private String name;
    private String contact;
    private String phone;
    private String address;
    private String status;
}
