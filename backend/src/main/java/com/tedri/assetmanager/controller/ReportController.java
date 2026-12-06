package com.tedri.assetmanager.controller;

import com.tedri.assetmanager.common.Result;
import com.tedri.assetmanager.security.DataScopeService;
import com.tedri.assetmanager.entity.Asset;
import com.tedri.assetmanager.entity.AssetCategory;
import com.tedri.assetmanager.entity.Organization;
import com.tedri.assetmanager.entity.StockItem;
import com.tedri.assetmanager.mapper.AssetCategoryMapper;
import com.tedri.assetmanager.mapper.AssetMapper;
import com.tedri.assetmanager.mapper.OrganizationMapper;
import com.tedri.assetmanager.mapper.StockItemMapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {
    private final AssetMapper assetMapper;
    private final AssetCategoryMapper categoryMapper;
    private final OrganizationMapper organizationMapper;
    private final StockItemMapper stockItemMapper;
    private final DataScopeService dataScope;

    public ReportController(AssetMapper assetMapper, AssetCategoryMapper categoryMapper,
                            OrganizationMapper organizationMapper, StockItemMapper stockItemMapper,
                            DataScopeService dataScope) {
        this.assetMapper = assetMapper;
        this.categoryMapper = categoryMapper;
        this.organizationMapper = organizationMapper;
        this.stockItemMapper = stockItemMapper;
        this.dataScope = dataScope;
    }

    @GetMapping("/overview")
    public Result<Map<String, Object>> overview(@RequestParam(required = false) Long orgId,
                                                @RequestParam(required = false) Long categoryId) {
        List<Asset> assets = dataScope.visibleAssets().stream()
                .filter(a -> orgId == null || orgId.equals(a.getOrgId()))
                .filter(a -> categoryId == null || categoryId.equals(a.getCategoryId()))
                .toList();
        Map<String, Long> byStatus = assets.stream().collect(Collectors.groupingBy(
                a -> a.getStatus() == null ? "待完善" : a.getStatus(), LinkedHashMap::new, Collectors.counting()));
        BigDecimal totalValue = assets.stream()
                .map(a -> a.getOriginalValue() == null ? BigDecimal.ZERO : a.getOriginalValue())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal netValue = assets.stream()
                .map(a -> a.getNetValue() == null ? BigDecimal.ZERO : a.getNetValue())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        List<StockItem> items = dataScope.visibleStockItems();
        long warnings = items.stream().filter(i -> i.getQuantity() != null && i.getMinStock() != null
                && i.getQuantity() <= i.getMinStock()).count();
        long stockQuantity = items.stream().mapToLong(i -> i.getQuantity() == null ? 0 : i.getQuantity()).sum();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("assetCount", assets.size());
        data.put("borrowedCount", byStatus.getOrDefault("已借出", 0L));
        data.put("scrappedCount", byStatus.getOrDefault("已报废", 0L));
        data.put("byStatus", byStatus);
        data.put("totalOriginalValue", totalValue);
        data.put("totalNetValue", netValue);
        data.put("stockItemCount", items.size());
        data.put("stockQuantity", stockQuantity);
        data.put("stockWarningCount", warnings);
        return Result.ok(data);
    }

    @GetMapping("/by-category")
    public Result<List<Map<String, Object>>> byCategory(@RequestParam(required = false) Long orgId) {
        Map<Long, String> names = categoryMapper.selectList(null).stream()
                .collect(Collectors.toMap(AssetCategory::getId, AssetCategory::getName, (a, b) -> a));
        Map<Long, Integer> counts = new LinkedHashMap<>();
        for (Asset asset : dataScope.visibleAssets()) {
            if (orgId != null && !orgId.equals(asset.getOrgId())) continue;
            if (asset.getCategoryId() == null) continue;
            counts.merge(asset.getCategoryId(), 1, Integer::sum);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        counts.forEach((id, count) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("categoryId", String.valueOf(id));
            row.put("categoryName", names.getOrDefault(id, "未分类"));
            row.put("count", count);
            rows.add(row);
        });
        rows.sort((a, b) -> Integer.compare((Integer) b.get("count"), (Integer) a.get("count")));
        return Result.ok(rows);
    }

    @GetMapping("/by-organization")
    public Result<List<Map<String, Object>>> byOrganization() {
        Map<Long, String> names = dataScope.visibleOrganizations().stream()
                .collect(Collectors.toMap(Organization::getId, Organization::getName, (a, b) -> a));
        Map<Long, Integer> counts = new LinkedHashMap<>();
        for (Asset asset : dataScope.visibleAssets()) {
            if (asset.getOrgId() == null) continue;
            counts.merge(asset.getOrgId(), 1, Integer::sum);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        counts.forEach((id, count) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("orgId", String.valueOf(id));
            row.put("orgName", names.getOrDefault(id, "未知组织"));
            row.put("count", count);
            rows.add(row);
        });
        rows.sort((a, b) -> Integer.compare((Integer) b.get("count"), (Integer) a.get("count")));
        return Result.ok(rows);
    }
}
