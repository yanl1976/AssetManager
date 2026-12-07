package com.tedri.assetmanager.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class Requests {
    private Requests() {
    }

    @Data
    public static class LoginRequest {
        @NotBlank(message = "用户名不能为空")
        private String username;
        @NotBlank(message = "密码不能为空")
        private String password;
    }

    @Data
    public static class PasswordRequest {
        @NotBlank(message = "原密码不能为空")
        private String oldPassword;
        @NotBlank(message = "新密码不能为空")
        private String newPassword;
    }

    @Data
    public static class AssetMoveRequest {
        @NotNull(message = "资产ID不能为空")
        private Long assetId;
        private String toUser;
        private Long toPersonId;
        private String toDept;
        private Long fromOrg;
        private Long toOrg;
        private LocalDate applyDate;
        private String remark;
    }

    @Data
    public static class ReturnRequest {
        @NotNull(message = "资产ID不能为空")
        private Long assetId;
        private String handler;
        private LocalDate handleDate;
        private String remark;
    }

    @Data
    public static class ScrapRequest {
        @NotNull(message = "资产ID不能为空")
        private Long assetId;
        private String applicant;
        private LocalDate applyDate;
        private String scrapReason;
        private String assetCondition;
    }

    @Data
    public static class ScrapReviewRequest {
        private Long id;
        private Boolean approved;
        private String reviewer;
        private LocalDate reviewDate;
        private String reviewRemark;
        private String disposalMethod;
        private LocalDate disposalDate;
        private String disposalRemark;
    }

    @Data
    public static class ExchangeRequest {
        private Long oldAssetId;
        private Long newAssetId;
        private String oldAssetIds;
        private String newItemIds;
        private Long newItemId;
        private String newItemName;
        private String applicant;
        private LocalDate applyDate;
        private String reason;
        private String oldWearLevel;
    }

    @Data
    public static class ExchangeReviewRequest {
        private Long id;
        private Boolean approved;
        private String reviewer;
        private LocalDate reviewDate;
        private String reviewRemark;
    }

    @Data
    public static class SystemInitRequest {
        @NotBlank(message = "管理员密码不能为空")
        private String password;
        private List<String> items;
    }

    @Data
    public static class ApprovalItem {
        private String type;
        private Long id;
        private String title;
        private String applicant;
        private LocalDate applyDate;
        private String summary;
        private Long assetId;
        private String assetNo;
        private String assetName;
        private String result;
        private String reviewer;
        private LocalDate approvalDate;
    }

    @Data
    public static class ApprovalReviewRequest {
        @NotBlank(message = "审批类型不能为空")
        private String type;
        @NotNull(message = "审批记录ID不能为空")
        private Long id;
        @NotNull(message = "审批结果不能为空")
        private Boolean approved;
        private String reviewer;
        private LocalDate reviewDate;
        private String reviewRemark;
        private String disposalMethod;
        private LocalDate disposalDate;
        private String disposalRemark;
    }

    @Data
    public static class RepairStartRequest {
        @NotNull(message = "资产ID不能为空")
        private Long assetId;
        private String repairType;
        private LocalDate repairDate;
        private String repairDesc;
        private String handler;
        private String repairMethod;
        private String repairVendor;
        private String attachments;
    }

    @Data
    public static class RepairFinishRequest {
        @NotNull(message = "维修记录ID不能为空")
        private Long id;
        @NotBlank(message = "维修结果不能为空")
        private String repairResult;
        private BigDecimal repairCost;
        private String afterRepair;
        private String repairResultDesc;
        private LocalDate repairCompleteDate;
        private String attachments;
    }

    @Data
    public static class DisposeRequest {
        @NotNull(message = "报废申请ID不能为空")
        private Long applicationId;
        private String disposalMethod;
        private LocalDate disposalDate;
        private String disposalRemark;
    }

    @Data
    public static class StockMoveRequest {
        @NotNull(message = "物资ID不能为空")
        private Long itemId;
        @NotBlank(message = "出入库类型不能为空")
        private String recordType;
        @NotNull(message = "数量不能为空")
        private Integer quantity;
        private BigDecimal price;
        private String applicant;
        private String handler;
        private LocalDate handleDate;
        private String remark;
    }
}
