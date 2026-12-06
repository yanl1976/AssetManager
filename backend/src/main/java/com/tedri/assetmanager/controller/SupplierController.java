package com.tedri.assetmanager.controller;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tedri.assetmanager.common.CrudController;
import com.tedri.assetmanager.entity.Supplier;
import com.tedri.assetmanager.mapper.SupplierMapper;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/suppliers")
public class SupplierController extends CrudController<Supplier> {
    private final SupplierMapper mapper;

    public SupplierController(SupplierMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    protected BaseMapper<Supplier> mapper() {
        return mapper;
    }
}
