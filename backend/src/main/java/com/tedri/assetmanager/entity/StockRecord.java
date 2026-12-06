package com.tedri.assetmanager.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.tedri.assetmanager.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("stock_record")
public class StockRecord extends BaseEntity {
    private Long itemId;
    private String recordType;
    private Integer quantity;
    private BigDecimal price;
    private BigDecimal total;
    private String applicant;
    private String handler;
    private LocalDate handleDate;
    private String remark;
}
