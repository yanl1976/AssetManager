package com.tedri.assetmanager.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tedri.assetmanager.entity.Asset;
import com.tedri.assetmanager.entity.AssetCategory;
import com.tedri.assetmanager.entity.AssetTransaction;
import com.tedri.assetmanager.entity.Organization;
import com.tedri.assetmanager.entity.StockCategory;
import com.tedri.assetmanager.entity.StockItem;
import com.tedri.assetmanager.mapper.AssetCategoryMapper;
import com.tedri.assetmanager.mapper.AssetMapper;
import com.tedri.assetmanager.mapper.OrganizationMapper;
import com.tedri.assetmanager.mapper.StockCategoryMapper;
import com.tedri.assetmanager.mapper.StockItemMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class DataScopeService {
    private final OrganizationMapper organizationMapper;
    private final AssetCategoryMapper categoryMapper;
    private final StockCategoryMapper stockCategoryMapper;
    private final AssetMapper assetMapper;
    private final StockItemMapper stockItemMapper;

    public DataScopeService(OrganizationMapper organizationMapper, AssetCategoryMapper categoryMapper,
                            StockCategoryMapper stockCategoryMapper, AssetMapper assetMapper,
                            StockItemMapper stockItemMapper) {
        this.organizationMapper = organizationMapper;
        this.categoryMapper = categoryMapper;
        this.stockCategoryMapper = stockCategoryMapper;
        this.assetMapper = assetMapper;
        this.stockItemMapper = stockItemMapper;
    }

    public boolean isAdmin() {
        return SecurityUtils.isAdmin();
    }

    /** null 表示不限制；空集合表示无权访问任何记录。 */
    public Set<Long> visibleOrgIds() {
        if (isAdmin()) return null;
        LoginUser user = SecurityUtils.currentUser();
        if (user == null) return Collections.emptySet();
        LinkedHashSet<Long> seeds = new LinkedHashSet<>(user.getOrgIds());
        if (user.getOrgId() != null) seeds.add(user.getOrgId());
        if (seeds.isEmpty()) return Collections.emptySet();
        return expand(seeds, organizationMapper.selectList(null), Organization::getId, Organization::getParentId);
    }

    public Set<Long> visibleCategoryIds() {
        if (isAdmin()) return null;
        LoginUser user = SecurityUtils.currentUser();
        if (user == null || user.getCategoryIds().isEmpty()) return Collections.emptySet();
        return expand(new LinkedHashSet<>(user.getCategoryIds()), categoryMapper.selectList(null),
                AssetCategory::getId, AssetCategory::getParentId);
    }

    public Set<Long> visibleStockCategoryIds() {
        if (isAdmin()) return null;
        LoginUser user = SecurityUtils.currentUser();
        if (user == null || user.getStockCategoryIds().isEmpty()) return Collections.emptySet();
        return expand(new LinkedHashSet<>(user.getStockCategoryIds()), stockCategoryMapper.selectList(null),
                StockCategory::getId, StockCategory::getParentId);
    }

    public void applyAssetWrapper(LambdaQueryWrapper<Asset> wrapper, Long requestedOrgId, Long requestedCategoryId) {
        Set<Long> orgs = visibleOrgIds();
        if (orgs != null) {
            if (requestedOrgId != null) {
                wrapper.eq(orgs.contains(requestedOrgId) ? Asset::getOrgId : Asset::getId,
                        orgs.contains(requestedOrgId) ? requestedOrgId : -1L);
            } else {
                applyInOrDeny(wrapper, Asset::getOrgId, Asset::getId, orgs);
            }
        } else if (requestedOrgId != null) {
            wrapper.eq(Asset::getOrgId, requestedOrgId);
        }
        Set<Long> categories = visibleCategoryIds();
        if (categories != null) {
            if (requestedCategoryId != null) {
                wrapper.eq(categories.contains(requestedCategoryId) ? Asset::getCategoryId : Asset::getId,
                        categories.contains(requestedCategoryId) ? requestedCategoryId : -1L);
            } else {
                applyInOrDeny(wrapper, Asset::getCategoryId, Asset::getId, categories);
            }
        } else if (requestedCategoryId != null) {
            wrapper.eq(Asset::getCategoryId, requestedCategoryId);
        }
    }

    public void applyTransactionWrapper(LambdaQueryWrapper<AssetTransaction> wrapper) {
        Set<Long> assetIds = visibleAssetIds();
        if (assetIds == null) return;
        if (assetIds.isEmpty()) {
            wrapper.eq(AssetTransaction::getId, -1L);
        } else {
            wrapper.in(AssetTransaction::getAssetId, assetIds);
        }
    }

    public List<Asset> visibleAssets() {
        LambdaQueryWrapper<Asset> wrapper = new LambdaQueryWrapper<>();
        applyAssetWrapper(wrapper, null, null);
        return assetMapper.selectList(wrapper);
    }

    public Set<Long> visibleAssetIds() {
        Set<Long> ids = new LinkedHashSet<>();
        for (Asset asset : visibleAssets()) ids.add(asset.getId());
        return isAdmin() ? null : ids;
    }

    public List<StockItem> visibleStockItems() {
        LambdaQueryWrapper<StockItem> wrapper = new LambdaQueryWrapper<>();
        Set<Long> categories = visibleStockCategoryIds();
        if (categories != null) applyInOrDeny(wrapper, StockItem::getCategoryId, StockItem::getId, categories);
        Set<Long> orgs = visibleOrgIds();
        if (orgs != null) applyInOrDeny(wrapper, StockItem::getOrgId, StockItem::getId, orgs);
        return stockItemMapper.selectList(wrapper);
    }

    public List<Organization> visibleOrganizations() {
        Set<Long> orgs = visibleOrgIds();
        if (orgs == null) return organizationMapper.selectList(null);
        if (orgs.isEmpty()) return Collections.emptyList();
        return organizationMapper.selectList(new LambdaQueryWrapper<Organization>().in(Organization::getId, orgs));
    }

    public boolean canAccessOrg(Long orgId) {
        if (isAdmin()) return true;
        if (orgId == null) return false;
        Set<Long> orgs = visibleOrgIds();
        return orgs != null && orgs.contains(orgId);
    }

    public boolean canAccessAsset(Asset asset) {
        if (isAdmin() || asset == null) return true;
        Set<Long> orgs = visibleOrgIds();
        Set<Long> categories = visibleCategoryIds();
        return (orgs == null || (asset.getOrgId() != null && orgs.contains(asset.getOrgId())))
                && (categories == null || (asset.getCategoryId() != null && categories.contains(asset.getCategoryId())));
    }

    public Map<String, Object> currentScope() {
        Map<String, Object> data = new HashMap<>();
        data.put("admin", isAdmin());
        LoginUser user = SecurityUtils.currentUser();
        data.put("orgId", user == null ? null : user.getOrgId());
        data.put("orgIds", user == null ? Collections.emptyList() : new ArrayList<>(user.getOrgIds()));
        data.put("categoryIds", user == null ? Collections.emptyList() : new ArrayList<>(user.getCategoryIds()));
        data.put("stockCategoryIds", user == null ? Collections.emptyList() : new ArrayList<>(user.getStockCategoryIds()));
        data.put("permissions", user == null ? Collections.emptyList() : new ArrayList<>(user.getPermissions()));
        return data;
    }

    private static <T> void applyInOrDeny(LambdaQueryWrapper<T> wrapper,
                                          com.baomidou.mybatisplus.core.toolkit.support.SFunction<T, ?> column,
                                          com.baomidou.mybatisplus.core.toolkit.support.SFunction<T, ?> denyColumn,
                                          Set<Long> allowed) {
        if (allowed.isEmpty()) {
            wrapper.eq(denyColumn, -1L);
        } else {
            wrapper.in(column, allowed);
        }
    }

    private static <T, ID> Set<Long> expand(Set<Long> seeds, List<T> rows,
                                            java.util.function.Function<T, ID> idGetter,
                                            java.util.function.Function<T, ID> parentGetter) {
        Map<Long, List<Long>> children = new HashMap<>();
        for (T row : rows) {
            ID rawId = idGetter.apply(row);
            ID rawParent = parentGetter.apply(row);
            if (rawId == null) continue;
            Long id = ((Number) rawId).longValue();
            Long parent = rawParent == null ? null : ((Number) rawParent).longValue();
            children.computeIfAbsent(parent == null ? -1L : parent, k -> new ArrayList<>()).add(id);
        }
        LinkedHashSet<Long> result = new LinkedHashSet<>();
        Deque<Long> queue = new ArrayDeque<>(seeds);
        while (!queue.isEmpty()) {
            Long id = queue.poll();
            if (id == null || !result.add(id)) continue;
            queue.addAll(children.getOrDefault(id, Collections.emptyList()));
        }
        return result;
    }
}
