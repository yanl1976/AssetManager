package com.tedri.assetmanager.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tedri.assetmanager.common.BusinessException;
import com.tedri.assetmanager.common.CrudController;
import com.tedri.assetmanager.common.ErrorCode;
import com.tedri.assetmanager.common.Result;
import com.tedri.assetmanager.entity.Asset;
import com.tedri.assetmanager.entity.AssetTransaction;
import com.tedri.assetmanager.entity.Organization;
import com.tedri.assetmanager.entity.Person;
import com.tedri.assetmanager.mapper.AssetMapper;
import com.tedri.assetmanager.mapper.AssetTransactionMapper;
import com.tedri.assetmanager.mapper.PersonMapper;
import com.tedri.assetmanager.security.DataScopeService;
import com.tedri.assetmanager.security.LoginUser;
import com.tedri.assetmanager.security.SecurityUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/persons")
public class PersonController extends CrudController<Person> {
    private final PersonMapper mapper;
    private final AssetMapper assetMapper;
    private final AssetTransactionMapper transactionMapper;
    private final DataScopeService dataScope;

    public PersonController(PersonMapper mapper, AssetMapper assetMapper,
                            AssetTransactionMapper transactionMapper, DataScopeService dataScope) {
        this.mapper = mapper;
        this.assetMapper = assetMapper;
        this.transactionMapper = transactionMapper;
        this.dataScope = dataScope;
    }

    @Override
    protected BaseMapper<Person> mapper() {
        return mapper;
    }

    @Override
    protected QueryWrapper<Person> queryWrapper() {
        QueryWrapper<Person> wrapper = new QueryWrapper<>();
        java.util.Set<Long> orgs = dataScope.visibleOrgIds();
        if (orgs != null) {
            if (orgs.isEmpty()) wrapper.eq("id", -1L);
            else wrapper.in("org_id", orgs);
        }
        wrapper.orderByAsc("id");
        return wrapper;
    }

    /** 员工卡片：按人员ID精确查领用资产；历史无ID时回退姓名精确匹配。 */
    @GetMapping("/{id}/assets")
    @PreAuthorize("hasRole('ADMIN') or hasAnyAuthority('PERM_basic_list','PERM_asset_borrow','PERM_asset_list')")
    public Result<List<Asset>> personAssets(@PathVariable Long id) {
        Person person = mapper.selectById(id);
        if (person == null) throw new BusinessException(ErrorCode.NOT_FOUND, "人员不存在");
        if (!dataScope.canAccessOrg(person.getOrgId())) throw new BusinessException(ErrorCode.DATA_SCOPE_DENIED, "超出数据权限范围");
        LambdaQueryWrapper<Asset> wrapper = new LambdaQueryWrapper<>();
        dataScope.applyAssetWrapper(wrapper, null, null);
        wrapper.and(w -> w.eq(Asset::getKeeperPersonId, id));
        if (person.getName() != null && !person.getName().isBlank()) {
            wrapper.or().eq(Asset::getKeeper, person.getName());
        }
        wrapper.eq(Asset::getDeleted, 0).orderByDesc(Asset::getId);
        return Result.ok(assetMapper.selectList(wrapper));
    }

    /** 员工卡片：按人员ID精确查关联流水；历史无ID时回退姓名精确匹配。 */
    @GetMapping("/{id}/transactions")
    @PreAuthorize("hasRole('ADMIN') or hasAnyAuthority('PERM_basic_list','PERM_asset_borrow','PERM_asset_list')")
    public Result<List<AssetTransaction>> personTransactions(@PathVariable Long id) {
        Person person = mapper.selectById(id);
        if (person == null) throw new BusinessException(ErrorCode.NOT_FOUND, "人员不存在");
        if (!dataScope.canAccessOrg(person.getOrgId())) throw new BusinessException(ErrorCode.DATA_SCOPE_DENIED, "超出数据权限范围");
        LambdaQueryWrapper<AssetTransaction> wrapper = new LambdaQueryWrapper<>();
        wrapper.and(w -> w.eq(AssetTransaction::getToPersonId, id).or().eq(AssetTransaction::getFromPersonId, id));
        if (person.getName() != null && !person.getName().isBlank()) {
            wrapper.or(w -> w.eq(AssetTransaction::getToUser, person.getName()).or().eq(AssetTransaction::getFromUser, person.getName()));
        }
        wrapper.orderByDesc(AssetTransaction::getId);
        return Result.ok(transactionMapper.selectList(wrapper));
    }

    /** 人员搜索（需登录，带数据作用域），供各业务选人使用。 */
    @GetMapping("/search")
    @PreAuthorize("hasRole('ADMIN') or hasAnyAuthority('PERM_basic_list','PERM_basic_edit','PERM_asset_borrow','PERM_asset_edit')")
    public Result<List<Person>> search(@RequestParam(required = false) String keyword) {
        LambdaQueryWrapper<Person> wrapper = new LambdaQueryWrapper<>();
        java.util.Set<Long> orgs = dataScope.visibleOrgIds();
        if (orgs != null) {
            if (orgs.isEmpty()) wrapper.eq(Person::getId, -1L);
            else wrapper.in(Person::getOrgId, orgs);
        }
        String kw = keyword == null ? "" : keyword.trim();
        if (!kw.isEmpty()) {
            wrapper.and(w -> w.like(Person::getName, kw).or().like(Person::getJobNumber, kw));
        }
        wrapper.orderByAsc(Person::getId).last("LIMIT 50");
        List<Person> rows = mapper.selectList(wrapper);
        fillOrgName(rows);
        return Result.ok(rows);
    }

    /** 按组织精确查询人员（旧系统语义：人员挂在具体 org_id 下）。 */
    @GetMapping("/by-org")
    @PreAuthorize("hasRole('ADMIN') or hasAnyAuthority('PERM_basic_list','PERM_basic_edit')")
    public Result<List<Person>> byOrg(@RequestParam Long orgId,
                                      @RequestParam(required = false) String keyword) {
        boolean global = orgId != null && orgId == 0L;
        if (!global && !dataScope.canAccessOrg(orgId)) throw new BusinessException(ErrorCode.DATA_SCOPE_DENIED, "超出数据权限范围");
        LambdaQueryWrapper<Person> wrapper = new LambdaQueryWrapper<>();
        if (global) {
            java.util.Set<Long> orgs = dataScope.visibleOrgIds();
            if (orgs != null) {
                if (orgs.isEmpty()) wrapper.eq(Person::getId, -1L);
                else wrapper.in(Person::getOrgId, orgs);
            }
        } else {
            wrapper.eq(Person::getOrgId, orgId);
        }
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w.like(Person::getName, keyword).or().like(Person::getJobNumber, keyword));
        }
        wrapper.orderByAsc(Person::getId);
        List<Person> rows = mapper.selectList(wrapper);
        fillOrgName(rows);
        fillGroupId(rows);
        return Result.ok(rows);
    }

    /** 人员所属集团（顶层组织）按 org_id 的父组织推导（生产数据 group_id 全为空）。 */
    private void fillGroupId(List<Person> rows) {
        Map<Long, Organization> orgMap = new LinkedHashMap<>();
        for (Organization org : dataScope.visibleOrganizations()) orgMap.put(org.getId(), org);
        for (Person p : rows) {
            Organization org = orgMap.get(p.getOrgId());
            if (org != null && org.getParentId() != null) p.setGroupId(org.getParentId());
        }
    }

    /** 各组织直接所属人员数（按 org_id 精确统计，与旧系统人员行归属一致）。 */
    @GetMapping("/counts-by-org")
    public Result<Map<Long, Integer>> countsByOrg() {
        Map<Long, Integer> result = new LinkedHashMap<>();
        List<Person> all = mapper.selectList(queryWrapper());
        for (Organization org : dataScope.visibleOrganizations()) result.put(org.getId(), 0);
        for (Person p : all) if (p.getOrgId() != null) result.merge(p.getOrgId(), 1, Integer::sum);
        return Result.ok(result);
    }

    private java.util.Set<Long> visibleOrgUnder(Long rootId) {
        java.util.List<Organization> all = dataScope.visibleOrganizations();
        java.util.LinkedHashSet<Long> seeds = new java.util.LinkedHashSet<>();
        seeds.add(rootId);
        java.util.LinkedHashSet<Long> result = new java.util.LinkedHashSet<>();
        java.util.Deque<Long> queue = new java.util.ArrayDeque<>(seeds);
        while (!queue.isEmpty()) {
            Long id = queue.poll();
            if (id == null || !result.add(id)) continue;
            for (Organization org : all) if (rootId.equals(org.getParentId())) queue.add(org.getId());
        }
        return result;
    }

    private void fillOrgName(List<Person> rows) {
        Map<Long, String> names = new LinkedHashMap<>();
        for (Organization org : dataScope.visibleOrganizations()) names.put(org.getId(), org.getName());
        for (Person p : rows) p.setOrgName(names.get(p.getOrgId()));
    }

    @GetMapping("/export")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_basic_edit')")
    public ResponseEntity<byte[]> export() {
        StringBuilder csv = new StringBuilder("\uFEFF工号,姓名,部门,岗位,电话,邮箱,状态,组织ID\n");
        for (Person person : mapper.selectList(queryWrapper())) {
            csv.append(cell(person.getJobNumber())).append(',')
                    .append(cell(person.getName())).append(',')
                    .append(cell(person.getDept())).append(',')
                    .append(cell(person.getPosition())).append(',')
                    .append(cell(person.getPhone())).append(',')
                    .append(cell(person.getEmail())).append(',')
                    .append(cell(statusLabel(person.getStatus()))).append(',')
                    .append(cell(person.getOrgId())).append('\n');
        }
        return ResponseEntity.ok()
                .contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=persons.csv")
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping("/import")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_basic_edit')")
    @Transactional(rollbackFor = Exception.class)
    public Result<Map<String, Object>> importCsv(@RequestParam("file") MultipartFile file) throws IOException {
        String content = new String(file.getBytes(), StandardCharsets.UTF_8).replaceFirst("^\uFEFF", "");
        List<String[]> rows = parseCsv(content);
        if (rows.isEmpty()) throw new BusinessException(ErrorCode.BAD_REQUEST, "CSV 为空");
        Map<String, Integer> headers = new LinkedHashMap<>();
        for (int i = 0; i < rows.get(0).length; i++) headers.put(rows.get(0)[i].trim(), i);
        int imported = 0;
        int skipped = 0;
        for (int r = 1; r < rows.size(); r++) {
            String[] row = rows.get(r);
            if (row.length == 1 && row[0].isBlank()) continue;
            Person person = new Person();
            person.setJobNumber(value(row, headers, "工号", "jobNumber"));
            person.setName(value(row, headers, "姓名", "name"));
            person.setDept(value(row, headers, "部门", "dept"));
            person.setPosition(value(row, headers, "岗位", "position"));
            person.setPhone(value(row, headers, "电话", "phone"));
            person.setEmail(value(row, headers, "邮箱", "email"));
            String status = value(row, headers, "状态", "status");
            person.setStatus(normalizeStatus(status));
            String org = value(row, headers, "组织ID", "orgId");
            if (!org.isBlank()) {
                try { person.setOrgId(Long.valueOf(org)); }
                catch (NumberFormatException e) { throw new BusinessException(ErrorCode.BAD_REQUEST, "第 " + (r + 1) + " 行组织ID非法：" + org); }
            }
            if (!allowedOrg(person.getOrgId())) {
                skipped++;
                continue;
            }
            Person existing = person.getJobNumber() == null || person.getJobNumber().isBlank() ? null
                    : mapper.selectOne(new LambdaQueryWrapper<Person>().eq(Person::getJobNumber, person.getJobNumber()).last("LIMIT 1"));
            if (existing == null) mapper.insert(person);
            else {
                person.setId(existing.getId());
                mapper.updateById(person);
            }
            imported++;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("imported", imported);
        result.put("skipped", skipped);
        return Result.ok(result);
    }

    private boolean allowedOrg(Long orgId) {
        if (orgId == null) return false;
        return dataScope.canAccessOrg(orgId);
    }

    @Override
    @PostMapping
    public Result<Long> create(@RequestBody Person entity) {
        if (!allowedOrg(entity.getOrgId())) throw new BusinessException(ErrorCode.DATA_SCOPE_DENIED, "超出数据权限范围");
        return super.create(entity);
    }

    @Override
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody Person entity) {
        Person existing = mapper.selectById(id);
        if (existing == null) throw new BusinessException(ErrorCode.NOT_FOUND);
        if (!allowedOrg(existing.getOrgId()) || !allowedOrg(entity.getOrgId())) {
            throw new BusinessException(ErrorCode.DATA_SCOPE_DENIED, "超出数据权限范围");
        }
        return super.update(id, entity);
    }

    @Override
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        Person existing = mapper.selectById(id);
        if (existing == null) throw new BusinessException(ErrorCode.NOT_FOUND);
        if (!allowedOrg(existing.getOrgId())) throw new BusinessException(ErrorCode.DATA_SCOPE_DENIED, "超出数据权限范围");
        return super.delete(id);
    }

    private static String normalizeStatus(String status) {
        if (status == null || status.isBlank()) return "active";
        if ("在职".equals(status)) return "active";
        if ("离职".equals(status)) return "inactive";
        return status;
    }

    private static String statusLabel(String status) {
        if ("inactive".equals(status)) return "离职";
        if ("active".equals(status) || status == null || status.isBlank()) return "在职";
        return status;
    }

    private static String value(String[] row, Map<String, Integer> headers, String zh, String en) {
        Integer index = headers.containsKey(zh) ? headers.get(zh) : headers.get(en);
        if (index == null || index >= row.length) return "";
        return row[index].trim().replaceAll("^\"|\"$", "");
    }

    private static String cell(Object value) {
        if (value == null) return "";
        String text = String.valueOf(value);
        return text.contains(",") || text.contains("\"") ? "\"" + text.replace("\"", "\"\"") + "\"" : text;
    }

    private static List<String[]> parseCsv(String content) {
        List<String[]> rows = new ArrayList<>();
        for (String line : content.split("\\r?\\n")) {
            if (line.isBlank()) continue;
            List<String> cells = new ArrayList<>();
            boolean quoted = false;
            StringBuilder cell = new StringBuilder();
            for (int i = 0; i < line.length(); i++) {
                char ch = line.charAt(i);
                if (ch == '"') {
                    if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else quoted = !quoted;
                } else if (ch == ',' && !quoted) {
                    cells.add(cell.toString());
                    cell.setLength(0);
                } else cell.append(ch);
            }
            cells.add(cell.toString());
            rows.add(cells.toArray(new String[0]));
        }
        return rows;
    }
}
