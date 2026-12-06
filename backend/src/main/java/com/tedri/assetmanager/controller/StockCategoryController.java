package com.tedri.assetmanager.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tedri.assetmanager.common.CrudController;
import com.tedri.assetmanager.entity.StockCategory;
import com.tedri.assetmanager.mapper.StockCategoryMapper;
import com.tedri.assetmanager.security.LoginUser;
import com.tedri.assetmanager.security.SecurityUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/stock-categories")
public class StockCategoryController extends CrudController<StockCategory> {
    private final StockCategoryMapper mapper;

    public StockCategoryController(StockCategoryMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    protected BaseMapper<StockCategory> mapper() {
        return mapper;
    }

    @Override
    protected QueryWrapper<StockCategory> queryWrapper() {
        QueryWrapper<StockCategory> wrapper = new QueryWrapper<>();
        LoginUser user = SecurityUtils.currentUser();
        if (user != null && !SecurityUtils.isAdmin() && !user.getStockCategoryIds().isEmpty()) {
            wrapper.in("id", user.getStockCategoryIds());
        }
        wrapper.orderByAsc("id");
        return wrapper;
    }
}
