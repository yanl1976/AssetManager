package com.tedri.assetmanager.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tedri.assetmanager.common.CrudController;
import com.tedri.assetmanager.entity.AssetCategory;
import com.tedri.assetmanager.mapper.AssetCategoryMapper;
import com.tedri.assetmanager.security.LoginUser;
import com.tedri.assetmanager.security.SecurityUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/asset-categories")
public class AssetCategoryController extends CrudController<AssetCategory> {
    private final AssetCategoryMapper mapper;

    public AssetCategoryController(AssetCategoryMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    protected BaseMapper<AssetCategory> mapper() {
        return mapper;
    }

    @Override
    protected QueryWrapper<AssetCategory> queryWrapper() {
        QueryWrapper<AssetCategory> wrapper = new QueryWrapper<>();
        LoginUser user = SecurityUtils.currentUser();
        if (user != null && !SecurityUtils.isAdmin() && !user.getCategoryIds().isEmpty()) {
            wrapper.in("id", user.getCategoryIds());
        }
        wrapper.orderByAsc("id");
        return wrapper;
    }
}
