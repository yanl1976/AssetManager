package com.tedri.assetmanager.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tedri.assetmanager.common.CrudController;
import com.tedri.assetmanager.entity.Organization;
import com.tedri.assetmanager.mapper.OrganizationMapper;
import com.tedri.assetmanager.security.LoginUser;
import com.tedri.assetmanager.security.SecurityUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/organizations")
public class OrganizationController extends CrudController<Organization> {
    private final OrganizationMapper mapper;

    public OrganizationController(OrganizationMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    protected BaseMapper<Organization> mapper() {
        return mapper;
    }

    @Override
    protected QueryWrapper<Organization> queryWrapper() {
        QueryWrapper<Organization> wrapper = new QueryWrapper<>();
        LoginUser user = SecurityUtils.currentUser();
        if (user != null && !SecurityUtils.isAdmin() && !user.getOrgIds().isEmpty()) {
            wrapper.in("org_type", "GROUP", "COMPANY").or()
                    .in("id", user.getOrgIds());
        }
        wrapper.orderByAsc("level", "id");
        return wrapper;
    }
}
