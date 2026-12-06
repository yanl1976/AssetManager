package com.tedri.assetmanager.controller;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tedri.assetmanager.common.CrudController;
import com.tedri.assetmanager.entity.AssetCodeRule;
import com.tedri.assetmanager.mapper.AssetCodeRuleMapper;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/code-rules")
public class AssetCodeRuleController extends CrudController<AssetCodeRule> {
    private final AssetCodeRuleMapper mapper;

    public AssetCodeRuleController(AssetCodeRuleMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    protected BaseMapper<AssetCodeRule> mapper() {
        return mapper;
    }
}
