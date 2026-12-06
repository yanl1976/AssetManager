package com.tedri.assetmanager.common;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

public abstract class CrudController<T extends BaseEntity> {
    protected abstract BaseMapper<T> mapper();

    protected QueryWrapper<T> queryWrapper() {
        return new QueryWrapper<>();
    }

    @GetMapping("/list")
    public Result<List<T>> list() {
        return Result.ok(mapper().selectList(queryWrapper()));
    }

    @GetMapping("/{id}")
    public Result<T> get(@PathVariable Long id) {
        T entity = mapper().selectById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return Result.ok(entity);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_basic_edit')")
    public Result<Long> create(@RequestBody T entity) {
        entity.setId(null);
        mapper().insert(entity);
        return Result.ok(entity.getId());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_basic_edit')")
    public Result<Void> update(@PathVariable Long id, @RequestBody T entity) {
        entity.setId(id);
        mapper().updateById(entity);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_basic_edit')")
    public Result<Void> delete(@PathVariable Long id) {
        mapper().deleteById(id);
        return Result.ok();
    }
}
