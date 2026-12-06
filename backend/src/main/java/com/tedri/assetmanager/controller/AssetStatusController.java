package com.tedri.assetmanager.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tedri.assetmanager.common.CrudController;
import com.tedri.assetmanager.entity.AssetStatus;
import com.tedri.assetmanager.mapper.AssetStatusMapper;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/asset-statuses")
public class AssetStatusController extends CrudController<AssetStatus> {
    private final AssetStatusMapper mapper;

    public AssetStatusController(AssetStatusMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    protected BaseMapper<AssetStatus> mapper() {
        return mapper;
    }

    @Override
    protected QueryWrapper<AssetStatus> queryWrapper() {
        return new QueryWrapper<AssetStatus>().orderByAsc("sort_order", "id");
    }
}
