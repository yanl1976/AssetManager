package com.tedri.assetmanager.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tedri.assetmanager.common.CrudController;
import com.tedri.assetmanager.entity.Person;
import com.tedri.assetmanager.mapper.PersonMapper;
import com.tedri.assetmanager.security.LoginUser;
import com.tedri.assetmanager.security.SecurityUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/persons")
public class PersonController extends CrudController<Person> {
    private final PersonMapper mapper;

    public PersonController(PersonMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    protected BaseMapper<Person> mapper() {
        return mapper;
    }

    @Override
    protected QueryWrapper<Person> queryWrapper() {
        QueryWrapper<Person> wrapper = new QueryWrapper<>();
        LoginUser user = SecurityUtils.currentUser();
        if (user != null && !SecurityUtils.isAdmin() && !user.getOrgIds().isEmpty()) {
            wrapper.in("org_id", user.getOrgIds());
        }
        wrapper.orderByAsc("id");
        return wrapper;
    }
}
