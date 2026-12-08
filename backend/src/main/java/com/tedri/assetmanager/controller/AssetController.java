package com.tedri.assetmanager.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.tedri.assetmanager.common.BusinessException;
import com.tedri.assetmanager.common.ErrorCode;
import com.tedri.assetmanager.common.Result;
import com.tedri.assetmanager.common.SimpleXlsx;
import com.tedri.assetmanager.entity.Asset;
import com.tedri.assetmanager.entity.AssetCategory;
import com.tedri.assetmanager.entity.Organization;
import com.tedri.assetmanager.mapper.AssetCategoryMapper;
import com.tedri.assetmanager.mapper.OrganizationMapper;
import com.tedri.assetmanager.service.AssetService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/assets")
public class AssetController {
    private static final List<SimpleXlsx.Column> EXPORT_COLUMNS = List.of(
            new SimpleXlsx.Column("资产编号", 18), new SimpleXlsx.Column("资产名称", 26),
            new SimpleXlsx.Column("分类", 16), new SimpleXlsx.Column("组织", 20),
            new SimpleXlsx.Column("品牌", 14), new SimpleXlsx.Column("型号", 18),
            new SimpleXlsx.Column("规格", 20), new SimpleXlsx.Column("序列号", 18),
            new SimpleXlsx.Column("领用人", 12), new SimpleXlsx.Column("使用部门", 18),
            new SimpleXlsx.Column("存放位置", 20), new SimpleXlsx.Column("购置日期", 13),
            new SimpleXlsx.Column("原值(元)", 14), new SimpleXlsx.Column("状态", 12),
            new SimpleXlsx.Column("购置金额(元)", 14), new SimpleXlsx.Column("备注", 24));

    private final AssetService assetService;
    private final AssetCategoryMapper categoryMapper;
    private final OrganizationMapper organizationMapper;

    public AssetController(AssetService assetService, AssetCategoryMapper categoryMapper,
                           OrganizationMapper organizationMapper) {
        this.assetService = assetService;
        this.categoryMapper = categoryMapper;
        this.organizationMapper = organizationMapper;
    }

    @GetMapping("/page")
    public Result<IPage<Asset>> page(@RequestParam(defaultValue = "1") long current,
                                     @RequestParam(defaultValue = "12") long size,
                                     @RequestParam(required = false) String keyword,
                                     @RequestParam(required = false) String status,
                                     @RequestParam(required = false) Long orgId,
                                     @RequestParam(required = false) Long categoryId,
                                     @RequestParam(required = false) String dept,
                                     @RequestParam(required = false) String brand,
                                     @RequestParam(required = false) String orgIds) {
        return Result.ok(assetService.page(current, size, keyword, status, orgId, categoryId, dept, brand, orgIds));
    }

    @GetMapping("/{id}")
    public Result<Asset> get(@PathVariable Long id) {
        return Result.ok(assetService.requireScoped(id));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_asset_add')")
    public Result<Long> create(@RequestBody Asset asset) {
        return Result.ok(assetService.create(asset));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_asset_edit')")
    public Result<Void> update(@PathVariable Long id, @RequestBody Asset asset) {
        assetService.requireScoped(id);
        asset.setId(id);
        assetService.save(asset);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_asset_edit')")
    public Result<Void> delete(@PathVariable Long id) {
        assetService.remove(id);
        return Result.ok();
    }

    @GetMapping("/next-no")
    public Result<String> nextNo(@RequestParam(required = false) Long categoryId) {
        return Result.ok(assetService.nextAssetNo(categoryId));
    }

    /** 领用部门选项：资产表真实 dept 值去重，用于台账搜索按领用部门过滤。 */
    @GetMapping("/depts")
    public Result<List<String>> depts() {
        return Result.ok(assetService.listDepts());
    }

    @GetMapping("/export")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_assets_export')")
    public void export(HttpServletResponse response,
                       @RequestParam(required = false) String keyword,
                       @RequestParam(required = false) String status,
                       @RequestParam(required = false) Long orgId,
                       @RequestParam(required = false) Long categoryId,
                       @RequestParam(required = false) String dept,
                       @RequestParam(required = false) String brand,
                       @RequestParam(required = false) String orgIds) throws IOException {
        List<Asset> assets = assetService.exportList(keyword, status, orgId, categoryId, dept, brand, orgIds);
        Map<Long, String> categoryNames = new HashMap<>();
        for (AssetCategory c : categoryMapper.selectList(null)) categoryNames.put(c.getId(), c.getName());
        Map<Long, String> orgNames = new HashMap<>();
        for (Organization o : organizationMapper.selectList(null)) orgNames.put(o.getId(), o.getName());

        StringBuilder subtitle = new StringBuilder("筛选条件：");
        subtitle.append("关键字=").append(blank(keyword)).append("；状态=").append(blank(status))
                .append("；分类=").append(blank(categoryNames.get(categoryId)))
                .append("；组织=").append(blank(orgNames.get(orgId)))
                .append("；部门=").append(blank(dept)).append("；品牌=").append(blank(brand))
                .append("；导出时间=").append(java.time.LocalDateTime.now()
                        .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))
                .append("；记录数=").append(assets.size());

        List<List<Object>> rows = new ArrayList<>();
        for (Asset a : assets) {
            rows.add(Arrays.asList(
                    a.getAssetNo(), a.getName(),
                    categoryNames.getOrDefault(a.getCategoryId(), ""),
                    orgNames.getOrDefault(a.getOrgId(), ""),
                    a.getBrand(), a.getModel(), a.getSpec(), a.getSerialNo(),
                    a.getKeeper(), a.getDept(), a.getLocation(),
                    a.getPurchaseDate() == null ? "" : a.getPurchaseDate().toString(),
                    a.getOriginalValue() == null ? BigDecimal.ZERO : a.getOriginalValue(),
                    a.getStatus(),
                    a.getPurchasePrice() == null ? BigDecimal.ZERO : a.getPurchasePrice(),
                    a.getRemark()));
        }
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''"
                + URLEncoder.encode("资产台账.xlsx", StandardCharsets.UTF_8));
        SimpleXlsx.write(response.getOutputStream(), "资产台账", subtitle.toString(),
                EXPORT_COLUMNS, rows, 12, "合计");
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? "全部" : value;
    }

    @PostMapping("/import")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_assets_import')")
    public Result<Map<String, Object>> importCsv(@RequestParam("file") MultipartFile file) throws IOException {
        if (file.isEmpty()) throw new BusinessException(ErrorCode.BAD_REQUEST, "文件为空");
        Map<String, Integer> indexes = new HashMap<>();
        int imported = 0;
        List<String> errors = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String header = reader.readLine();
            if (header == null) throw new BusinessException(ErrorCode.BAD_REQUEST, "缺少表头");
            List<String> columns = parseLine(header);
            for (int i = 0; i < columns.size(); i++) indexes.put(columns.get(i).replace("\uFEFF", "").trim(), i);
            for (String required : List.of("资产编号", "名称")) {
                if (!indexes.containsKey(required)) throw new BusinessException(ErrorCode.BAD_REQUEST, "缺少必需列：" + required);
            }
            String line;
            int rowNo = 1;
            while ((line = reader.readLine()) != null) {
                rowNo++;
                if (line.isBlank()) continue;
                try {
                    Asset asset = toAsset(parseLine(line), indexes);
                    assetService.createFromImport(asset);
                    imported++;
                } catch (Exception ex) {
                    errors.add("第" + rowNo + "行：" + ex.getMessage());
                }
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("imported", imported);
        result.put("skipped", errors.size());
        result.put("messages", errors);
        return Result.ok(result);
    }

    private static Asset toAsset(List<String> cells, Map<String, Integer> indexes) {
        Asset asset = new Asset();
        asset.setAssetNo(cell(cells, indexes, "资产编号"));
        asset.setName(cell(cells, indexes, "名称"));
        asset.setCategoryId(parseLong(cell(cells, indexes, "分类ID")));
        asset.setOrgId(parseLong(cell(cells, indexes, "组织ID")));
        asset.setBrand(cell(cells, indexes, "品牌"));
        asset.setModel(cell(cells, indexes, "型号"));
        asset.setSpec(cell(cells, indexes, "规格"));
        String date = cell(cells, indexes, "购置日期");
        if (!date.isEmpty()) asset.setPurchaseDate(LocalDate.parse(date));
        String price = cell(cells, indexes, "购置金额");
        if (!price.isEmpty()) asset.setPurchasePrice(new BigDecimal(price));
        asset.setStatus(AssetService.normalizeStatus(cell(cells, indexes, "状态")));
        asset.setKeeper(cell(cells, indexes, "保管人"));
        asset.setDept(cell(cells, indexes, "部门"));
        return asset;
    }

    private static String cell(List<String> cells, Map<String, Integer> indexes, String name) {
        Integer index = indexes.get(name);
        return index == null || index >= cells.size() ? "" : cells.get(index).trim();
    }

    private static Long parseLong(String value) {
        return value.isEmpty() ? null : Long.valueOf(value);
    }

    private static String escape(String value) {
        if (value == null) return "";
        return value.contains(",") || value.contains("\"") ? "\"" + value.replace("\"", "\"\"") + "\"" : value;
    }

    private static List<String> parseLine(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (c == ',' && !quoted) {
                cells.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        cells.add(current.toString());
        return cells;
    }
}
