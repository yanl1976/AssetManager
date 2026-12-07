package com.tedri.assetmanager.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.tedri.assetmanager.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("asset_transaction")
public class AssetTransaction extends BaseEntity {
    private Long assetId;
    private String transactionType;
    private String fromStatus;
    private String toStatus;
    private String fromUser;
    private String toUser;
    private Long fromPersonId;
    private Long toPersonId;
    private String fromDept;
    private String toDept;
    private Long fromOrg;
    private Long toOrg;
    private LocalDate applyDate;
    private LocalDate handleDate;
    private String handler;
    private String remark;
    private String status;
    private Integer quantity;
    private String approvalStatus;
    private String approver;
    private LocalDate approvalDate;
    private String approvalRemark;
    @TableField(exist = false)
    private String assetNo;
    @TableField(exist = false)
    private String assetName;
}
