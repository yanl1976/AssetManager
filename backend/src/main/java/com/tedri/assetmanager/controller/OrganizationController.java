package com.tedri.assetmanager.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tedri.assetmanager.common.BusinessException;
import com.tedri.assetmanager.common.CrudController;
import com.tedri.assetmanager.common.ErrorCode;
import com.tedri.assetmanager.common.Result;
import com.tedri.assetmanager.entity.Asset;
import com.tedri.assetmanager.entity.Organization;
import com.tedri.assetmanager.entity.Person;
import com.tedri.assetmanager.mapper.AssetMapper;
import com.tedri.assetmanager.mapper.OrganizationMapper;
import com.tedri.assetmanager.mapper.PersonMapper;
import com.tedri.assetmanager.security.DataScopeService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/organizations")
public class OrganizationController extends CrudController<Organization> {
    private final OrganizationMapper mapper;
    private final AssetMapper assetMapper;
    private final PersonMapper personMapper;
    private final DataScopeService dataScope;

    public OrganizationController(OrganizationMapper mapper, AssetMapper assetMapper,
                                  PersonMapper personMapper, DataScopeService dataScope) {
        this.mapper = mapper;
        this.assetMapper = assetMapper;
        this.personMapper = personMapper;
        this.dataScope = dataScope;
    }

    @Override
    protected BaseMapper<Organization> mapper() {
        return mapper;
    }

    @Override
    public Result<List<Organization>> list() {
        return Result.ok(dataScope.visibleOrganizations());
    }

    @Override
    public Result<Organization> get(@PathVariable Long id) {
        requireScope(id);
        Organization entity = mapper.selectById(id);
        if (entity == null) throw new BusinessException(ErrorCode.NOT_FOUND);
        return Result.ok(entity);
    }

    @GetMapping("/tree")
    public Result<List<Map<String, Object>>> tree() {
        List<Organization> organizations = dataScope.visibleOrganizations();
        Map<Long, Map<String, Object>> byId = new LinkedHashMap<>();
        for (Organization org : organizations) {
            Map<String, Object> node = new LinkedHashMap<>();
            node.put("id", org.getId());
            node.put("name", org.getName());
            node.put("parentId", org.getParentId());
            node.put("level", org.getLevel());
            node.put("code", org.getCode());
            node.put("orgType", org.getOrgType());
            node.put("status", org.getStatus());
            node.put("children", new ArrayList<Map<String, Object>>());
            byId.put(org.getId(), node);
        }
        List<Map<String, Object>> roots = new ArrayList<>();
        for (Organization org : organizations) {
            Map<String, Object> node = byId.get(org.getId());
            Map<String, Object> parent = org.getParentId() == null ? null : byId.get(org.getParentId());
            if (parent == null) roots.add(node);
            else ((List<Map<String, Object>>) parent.get("children")).add(node);
        }
        return Result.ok(roots);
    }

    @GetMapping("/scope")
    public Result<Map<String, Object>> scope() {
        return Result.ok(dataScope.currentScope());
    }

    @Override
    @PostMapping
    public Result<Long> create(@RequestBody Organization entity) {
        validate(entity);
        if (entity.getParentId() == null && !dataScope.isAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "仅管理员可创建顶级组织");
        }
        if (entity.getParentId() != null) requireScope(entity.getParentId());
        entity.setLevel(resolveLevel(entity.getParentId()));
        entity.setId(null);
        mapper.insert(entity);
        return Result.ok(entity.getId());
    }

    @Override
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody Organization entity) {
        requireScope(id);
        validate(entity);
        if (entity.getParentId() != null) {
            if (entity.getParentId().equals(id)) throw new BusinessException(ErrorCode.BAD_REQUEST, "父组织不能是自己");
            requireScope(entity.getParentId());
            if (isDescendant(entity.getParentId(), id)) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "父组织不能是自己的下级，否则会形成环路");
            }
        }
        entity.setId(id);
        entity.setLevel(resolveLevel(entity.getParentId()));
        mapper.updateById(entity);
        return Result.ok();
    }

    private void validate(Organization entity) {
        if (entity.getName() == null || entity.getName().isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "组织名称必填");
        }
        if (entity.getOrgType() != null && !entity.getOrgType().isBlank()
                && !java.util.List.of("GROUP", "COMPANY", "DEPT").contains(entity.getOrgType())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "组织类型必须为 GROUP/COMPANY/DEPT");
        }
        if (entity.getStatus() != null && !entity.getStatus().isBlank()
                && !java.util.List.of("active", "disabled").contains(entity.getStatus())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "组织状态必须为 active/disabled");
        }
        if (entity.getStatus() == null || entity.getStatus().isBlank()) entity.setStatus("active");
        if (entity.getOrgType() == null || entity.getOrgType().isBlank()) entity.setOrgType("DEPT");
    }

    /** parentCandidate 是否是 orgId 的后代（沿 parent 链向上查找）。 */
    private boolean isDescendant(Long parentCandidate, Long orgId) {
        Long cursor = parentCandidate;
        java.util.Set<Long> visited = new java.util.HashSet<>();
        while (cursor != null && visited.add(cursor)) {
            if (cursor.equals(orgId)) return true;
            Organization parent = mapper.selectById(cursor);
            cursor = parent == null ? null : parent.getParentId();
        }
        return false;
    }

    @Override
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        requireScope(id);
        Long children = mapper.selectCount(new LambdaQueryWrapper<Organization>().eq(Organization::getParentId, id));
        if (children != null && children > 0) throw new BusinessException(ErrorCode.CONFLICT, "存在下级组织，不能删除");
        Long assets = assetMapper.selectCount(new LambdaQueryWrapper<Asset>().eq(Asset::getOrgId, id));
        if (assets != null && assets > 0) throw new BusinessException(ErrorCode.CONFLICT, "组织下存在资产，不能删除");
        Long persons = personMapper.selectCount(new LambdaQueryWrapper<Person>().eq(Person::getOrgId, id));
        if (persons != null && persons > 0) throw new BusinessException(ErrorCode.CONFLICT, "组织下存在人员，不能删除");
        mapper.deleteById(id);
        return Result.ok();
    }

    private void requireScope(Long id) {
        Organization org = mapper.selectById(id);
        if (org == null) throw new BusinessException(ErrorCode.NOT_FOUND, "组织不存在");
        if (!dataScope.canAccessOrg(id)) throw new BusinessException(ErrorCode.DATA_SCOPE_DENIED, "超出数据权限范围");
    }

    private Integer resolveLevel(Long parentId) {
        if (parentId == null) return 1;
        Organization parent = mapper.selectById(parentId);
        if (parent == null) throw new BusinessException(ErrorCode.NOT_FOUND, "父组织不存在");
        return (parent.getLevel() == null ? 1 : parent.getLevel()) + 1;
    }

    @Override
    protected QueryWrapper<Organization> queryWrapper() {
        QueryWrapper<Organization> wrapper = new QueryWrapper<>();
        wrapper.orderByAsc("level", "id");
        return wrapper;
    }
}
