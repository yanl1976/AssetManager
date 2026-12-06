package com.tedri.assetmanager.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tedri.assetmanager.common.CrudController;
import com.tedri.assetmanager.entity.DepreciationRecord;
import com.tedri.assetmanager.mapper.DepreciationRecordMapper;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/depreciation-records")
public class DepreciationRecordController extends CrudController<DepreciationRecord> {
    private final DepreciationRecordMapper mapper;

    public DepreciationRecordController(DepreciationRecordMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    protected BaseMapper<DepreciationRecord> mapper() {
        return mapper;
    }

    @Override
    protected QueryWrapper<DepreciationRecord> queryWrapper() {
        return new QueryWrapper<DepreciationRecord>().orderByDesc("depreciation_year", "depreciation_month");
    }
}
