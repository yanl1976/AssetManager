package com.tedri.assetmanager.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.tedri.assetmanager.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("scrap_application")
public class ScrapApplication extends BaseEntity {
    private Long assetId;
    private String applicant;
    private LocalDate applyDate;
    private String scrapReason;
    private String assetCondition;
    private String status;
    private String reviewer;
    private LocalDate reviewDate;
    private String reviewRemark;
    private String disposalMethod;
    private LocalDate disposalDate;
    private String disposalRemark;
}
