package com.tedri.assetmanager.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tedri.assetmanager.common.BusinessException;
import com.tedri.assetmanager.common.ErrorCode;
import com.tedri.assetmanager.dto.Requests;
import com.tedri.assetmanager.entity.Asset;
import com.tedri.assetmanager.entity.AssetCodeRule;
import com.tedri.assetmanager.entity.AssetTransaction;
import com.tedri.assetmanager.entity.Organization;
import com.tedri.assetmanager.entity.Person;
import com.tedri.assetmanager.mapper.AssetCodeRuleMapper;
import com.tedri.assetmanager.mapper.AssetMapper;
import com.tedri.assetmanager.mapper.AssetTransactionMapper;
import com.tedri.assetmanager.mapper.OrganizationMapper;
import com.tedri.assetmanager.mapper.PersonMapper;
import com.tedri.assetmanager.security.DataScopeService;
import com.tedri.assetmanager.security.LoginUser;
import com.tedri.assetmanager.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class AssetService {
    public static final String STATUS_IN_STOCK = "在库";
    public static final String STATUS_BORROWED = "已借出";
    public static final String STATUS_REPAIRING = "维修中";
    public static final String STATUS_SCRAPPED = "已报废";
    public static final String STATUS_DISPOSED = "已处置";
    public static final Set<String> VALID_STATUSES = Set.of(
            STATUS_IN_STOCK, STATUS_BORROWED, STATUS_REPAIRING, STATUS_SCRAPPED, STATUS_DISPOSED);

    /** CSV 导入状态归一：旧值按确认口径映射，非法值拒绝入库。 */
    public static String normalizeStatus(String value) {
        if (value == null || value.isBlank()) return STATUS_IN_STOCK;
        String normalized = value.trim();
        if ("在用".equals(normalized)) return STATUS_BORROWED;
        if ("维修".equals(normalized)) return STATUS_REPAIRING;
        if ("已废弃".equals(normalized)) return STATUS_SCRAPPED;
        if (VALID_STATUSES.contains(normalized)) return normalized;
        throw new IllegalArgumentException("未知资产状态：" + normalized);
    }

    private final AssetMapper assetMapper;
    private final AssetTransactionMapper transactionMapper;
    private final AssetCodeRuleMapper codeRuleMapper;
    private final PersonMapper personMapper;
    private final OrganizationMapper organizationMapper;
    private final DataScopeService dataScope;

    public AssetService(AssetMapper assetMapper, AssetTransactionMapper transactionMapper,
                        AssetCodeRuleMapper codeRuleMapper, PersonMapper personMapper,
                        OrganizationMapper organizationMapper, DataScopeService dataScope) {
        this.assetMapper = assetMapper;
        this.transactionMapper = transactionMapper;
        this.codeRuleMapper = codeRuleMapper;
        this.personMapper = personMapper;
        this.organizationMapper = organizationMapper;
        this.dataScope = dataScope;
    }

    /** 按姓名解析人员部门，迁移旧系统「使用人↔使用部门」关联（姓名字符串关联）。 */
    public String resolveDept(String personName) {
        if (personName == null || personName.isBlank()) return null;
        Person person = personMapper.selectOne(new LambdaQueryWrapper<Person>()
                .eq(Person::getName, personName.trim()).last("LIMIT 1"));
        return person == null ? null : person.getDept();
    }

    /** 按姓名解析所属组织名，作为管理员接收资产时的所在部门（person.dept 常为空）。 */
    public String resolveOrgName(String personName) {
        if (personName == null || personName.isBlank()) return null;
        Person person = personMapper.selectOne(new LambdaQueryWrapper<Person>()
                .eq(Person::getName, personName.trim()).last("LIMIT 1"));
        if (person == null || person.getOrgId() == null) return null;
        Organization org = organizationMapper.selectById(person.getOrgId());
        return org == null ? null : org.getName();
    }

    private LambdaQueryWrapper<Asset> buildFilterWrapper(String keyword, String status, Long orgId, Long categoryId,
                                                          String dept, String brand, String orgIds) {
        LambdaQueryWrapper<Asset> wrapper = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w.like(Asset::getAssetNo, keyword)
                    .or().like(Asset::getName, keyword)
                    .or().like(Asset::getBrand, keyword)
                    .or().like(Asset::getModel, keyword)
                    .or().like(Asset::getSerialNo, keyword)
                    .or().like(Asset::getKeeper, keyword));
        }
        if (status != null && !status.isBlank()) wrapper.eq(Asset::getStatus, status);
        if (dept != null && !dept.isBlank()) wrapper.eq(Asset::getDept, dept);
        if (brand != null && !brand.isBlank()) wrapper.like(Asset::getBrand, brand);

        dataScope.applyAssetWrapper(wrapper, orgId, categoryId);
        if (orgIds != null && !orgIds.isBlank()) {
            java.util.List<Long> ids = new java.util.ArrayList<>();
            for (String part : orgIds.split(",")) {
                try {
                    long id = Long.parseLong(part.trim());
                    if (dataScope.canAccessOrg(id)) ids.add(id);
                } catch (NumberFormatException ignored) { /* 跳过非法值 */ }
            }
            if (ids.isEmpty()) wrapper.eq(Asset::getId, -1L);
            else wrapper.in(Asset::getOrgId, ids);
        }
        return wrapper;
    }

    /** 按类别分组降序：同类编号聚在一起，组内按末尾数字降序，不规则编号排最后。 */
    public static void sortAssetNos(List<Asset> assets) {
        Map<String, Long> maxByCategory = new HashMap<>();
        for (Asset asset : assets) {
            String category = categoryOf(asset.getAssetNo());
            if (category == null) continue;
            maxByCategory.merge(category, trailingNumber(asset.getAssetNo()), Math::max);
        }
        assets.sort((a, b) -> {
            String ca = categoryOf(a.getAssetNo());
            String cb = categoryOf(b.getAssetNo());
            if (ca == null || cb == null) {
                if (ca != null) return -1;
                if (cb != null) return 1;
                int noCmp = String.valueOf(b.getAssetNo()).compareTo(String.valueOf(a.getAssetNo()));
                return noCmp != 0 ? noCmp : Long.compare(idOf(b), idOf(a));
            }
            int groupCmp = Long.compare(maxByCategory.get(cb), maxByCategory.get(ca));
            if (groupCmp != 0) return groupCmp;
            int nameCmp = cb.compareTo(ca);
            if (nameCmp != 0) return nameCmp;
            int numCmp = Long.compare(trailingNumber(b.getAssetNo()), trailingNumber(a.getAssetNo()));
            if (numCmp != 0) return numCmp;
            int noCmp = String.valueOf(b.getAssetNo()).compareTo(String.valueOf(a.getAssetNo()));
            return noCmp != 0 ? noCmp : Long.compare(idOf(b), idOf(a));
        });
    }

    private static final Pattern TRAILING_NUMBER = Pattern.compile("(\\d+)$");

    /** 类别 = 最后一个连字符之前的前缀；无「前缀-纯数字」结构视为不规则。 */
    private static String categoryOf(String no) {
        if (no == null) return null;
        int dash = no.lastIndexOf('-');
        if (dash <= 0 || dash == no.length() - 1) return null;
        String suffix = no.substring(dash + 1);
        for (char ch : suffix.toCharArray()) {
            if (!Character.isDigit(ch)) return null;
        }
        return no.substring(0, dash);
    }

    private static long trailingNumber(String no) {
        if (no == null) return 0L;
        Matcher matcher = TRAILING_NUMBER.matcher(no);
        if (!matcher.find()) return 0L;
        try {
            return Long.parseLong(matcher.group(1));
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private static long idOf(Asset asset) {
        return asset.getId() == null ? 0L : asset.getId();
    }

    public IPage<Asset> page(long current, long size, String keyword, String status, Long orgId, Long categoryId,
                             String dept, String brand, String orgIds) {
        List<Asset> all = assetMapper.selectList(buildFilterWrapper(keyword, status, orgId, categoryId, dept, brand, orgIds));
        sortAssetNos(all);
        long total = all.size();
        int from = (int) Math.min((current - 1) * size, total);
        int to = (int) Math.min(from + size, total);
        Page<Asset> result = new Page<>(current, size, total);
        result.setRecords(new ArrayList<>(all.subList(from, to)));
        return result;
    }

    /** 按与列表页相同的过滤条件导出全部资产（不受分页限制）。 */
    public java.util.List<Asset> exportList(String keyword, String status, Long orgId, Long categoryId,
                                            String dept, String brand, String orgIds) {
        List<Asset> list = assetMapper.selectList(buildFilterWrapper(keyword, status, orgId, categoryId, dept, brand, orgIds));
        sortAssetNos(list);
        return list;
    }

    public Asset require(Long id) {
        Asset asset = assetMapper.selectById(id);
        if (asset == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "资产不存在");
        }
        return asset;
    }

    public Asset requireScoped(Long id) {
        Asset asset = require(id);
        if (!dataScope.canAccessAsset(asset)) {
            throw new BusinessException(ErrorCode.DATA_SCOPE_DENIED, "超出数据权限范围");
        }
        return asset;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(Asset asset) {
        if (asset.getAssetNo() == null || asset.getAssetNo().isBlank()) {
            asset.setAssetNo(generateAssetNo(asset.getCategoryId()));
        }
        Long exists = assetMapper.selectCount(new LambdaQueryWrapper<Asset>()
                .eq(Asset::getAssetNo, asset.getAssetNo())
                .eq(Asset::getDeleted, 0));
        if (exists != null && exists > 0) {
            throw new BusinessException(ErrorCode.CONFLICT, "资产编号已存在");
        }
        if (asset.getStatus() == null || asset.getStatus().isBlank()) {
            asset.setStatus(STATUS_IN_STOCK);
        }
        if (!dataScope.canAccessAsset(asset)) {
            throw new BusinessException(ErrorCode.DATA_SCOPE_DENIED, "超出数据权限范围");
        }
        asset.setId(null);
        assetMapper.insert(asset);
        return asset.getId();
    }

    /** CSV 导入建档：创建资产后追加一条“导入建档”流水，保证台账可从流水追溯。 */
    @Transactional(rollbackFor = Exception.class)
    public Long createFromImport(Asset asset) {
        Long id = create(asset);
        LocalDate date = asset.getRegisterDate() == null ? LocalDate.now() : asset.getRegisterDate();
        AssetTransaction tx = newTx(id, "导入建档", STATUS_IN_STOCK, asset.getStatus());
        tx.setToUser(asset.getKeeper());
        tx.setToDept(asset.getDept());
        tx.setApplyDate(date);
        tx.setHandleDate(date);
        tx.setRemark("CSV导入建档");
        transactionMapper.insert(tx);
        return id;
    }

    @Transactional(rollbackFor = Exception.class)
    public void borrow(Requests.AssetMoveRequest request) {
        Asset asset = requireScoped(request.getAssetId());
        String before = asset.getStatus();
        if (!STATUS_IN_STOCK.equals(before)) {
            throw new BusinessException(ErrorCode.CONFLICT, "仅「在库」资产可借用，当前状态：" + before);
        }
        boolean pending = crossOrg(asset.getOrgId(), request.getToOrg());
        AssetTransaction tx = newTx(asset.getId(), "借用", before, STATUS_BORROWED, pending);
        tx.setFromOrg(request.getFromOrg() != null ? request.getFromOrg() : asset.getOrgId());
        tx.setToOrg(request.getToOrg());
        tx.setFromUser(asset.getKeeper());
        tx.setFromPersonId(asset.getKeeperPersonId());
        tx.setFromDept(asset.getDept());
        tx.setToUser(request.getToUser());
        tx.setToPersonId(request.getToPersonId());
        tx.setToDept(request.getToDept() != null && !request.getToDept().isBlank()
                ? request.getToDept() : resolveDept(request.getToUser()));
        tx.setApplyDate(request.getApplyDate() == null ? LocalDate.now() : request.getApplyDate());
        tx.setHandleDate(pending ? null : LocalDate.now());
        tx.setRemark(request.getRemark());
        transactionMapper.insert(tx);
        if (!pending) applyTransaction(tx);
    }

    @Transactional(rollbackFor = Exception.class)
    public void returnAsset(Requests.ReturnRequest request) {
        Asset asset = requireScoped(request.getAssetId());
        if (!STATUS_BORROWED.equals(asset.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "仅「已借出」资产可归还，当前状态：" + asset.getStatus());
        }
        boolean pending = crossOrg(asset.getOrgId(), null);
        AssetTransaction tx = newTx(asset.getId(), "归还", STATUS_BORROWED, STATUS_IN_STOCK, pending);
        tx.setFromOrg(asset.getOrgId());
        tx.setFromUser(asset.getKeeper());
        tx.setFromPersonId(asset.getKeeperPersonId());
        tx.setFromDept(asset.getDept());
        tx.setHandler(request.getHandler() != null && !request.getHandler().isBlank()
                ? request.getHandler().trim() : operator());
        String receiver = tx.getHandler();
        tx.setToUser(receiver);
        tx.setToDept(resolveOrgName(receiver));
        tx.setHandleDate(pending ? null : (request.getHandleDate() == null ? LocalDate.now() : request.getHandleDate()));
        tx.setRemark(request.getRemark());
        transactionMapper.insert(tx);
        if (!pending) applyTransaction(tx);
    }

    @Transactional(rollbackFor = Exception.class)
    public void transfer(Requests.AssetMoveRequest request) {
        Asset asset = requireScoped(request.getAssetId());
        String before = asset.getStatus();
        boolean pending = crossOrg(asset.getOrgId(), request.getToOrg());
        AssetTransaction tx = newTx(asset.getId(), "转让", before, before, pending);
        tx.setFromOrg(request.getFromOrg() != null ? request.getFromOrg() : asset.getOrgId());
        tx.setToOrg(request.getToOrg());
        tx.setFromUser(asset.getKeeper());
        tx.setFromPersonId(asset.getKeeperPersonId());
        tx.setFromDept(asset.getDept());
        tx.setToUser(request.getToUser());
        tx.setToPersonId(request.getToPersonId());
        tx.setToDept(request.getToDept() != null && !request.getToDept().isBlank()
                ? request.getToDept() : resolveDept(request.getToUser()));
        tx.setApplyDate(request.getApplyDate() == null ? LocalDate.now() : request.getApplyDate());
        tx.setHandleDate(pending ? null : LocalDate.now());
        tx.setRemark(request.getRemark());
        transactionMapper.insert(tx);
        if (!pending) applyTransaction(tx);
    }

    public List<AssetTransaction> pendingTransactions() {
        LambdaQueryWrapper<AssetTransaction> wrapper = new LambdaQueryWrapper<AssetTransaction>()
                .eq(AssetTransaction::getApprovalStatus, "pending");
        dataScope.applyTransactionWrapper(wrapper);
        wrapper.orderByAsc(AssetTransaction::getApplyDate, AssetTransaction::getId);
        return transactionMapper.selectList(wrapper);
    }

    @Transactional(rollbackFor = Exception.class)
    public String reviewTransaction(Requests.ApprovalReviewRequest request) {
        AssetTransaction tx = transactionMapper.selectById(request.getId());
        if (tx == null) throw new BusinessException(ErrorCode.NOT_FOUND, "审批流水不存在");
        requireScoped(tx.getAssetId());
        if (!"pending".equals(tx.getApprovalStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "该流水已审批");
        }
        boolean approved = Boolean.TRUE.equals(request.getApproved());
        String driftRemark = null;
        if (approved) {
            Asset asset = require(tx.getAssetId());
            String expected = tx.getFromStatus();
            String current = asset.getStatus();
            if (expected != null && !expected.equals(current)) {
                approved = false;
                driftRemark = "自动拒绝：资产当前状态「" + current + "」与流水前置状态「" + expected
                        + "」不一致（状态已漂移），未执行资产变更";
            }
        }
        String remark = request.getReviewRemark();
        if (driftRemark != null) {
            remark = (remark == null || remark.isBlank() ? "" : remark + "；") + driftRemark;
        }
        tx.setApprovalStatus(approved ? "approved" : "rejected");
        tx.setStatus(approved ? "completed" : "rejected");
        tx.setApprover(request.getReviewer() == null ? operator() : request.getReviewer());
        tx.setApprovalDate(request.getReviewDate() == null ? LocalDate.now() : request.getReviewDate());
        tx.setApprovalRemark(remark);
        tx.setHandleDate(approved ? LocalDate.now() : null);
        transactionMapper.updateById(tx);
        if (approved) applyTransaction(tx);
        return driftRemark;
    }

    @Transactional(rollbackFor = Exception.class)
    public void setStatus(Long assetId, String status, String transactionType, String remark) {
        finishRepairInternal(assetId, status, transactionType, remark, false, null, null);
    }

    /** 状态变更但保留借用人/部门，并把人员-部门信息写入流水（维修场景）。 */
    @Transactional(rollbackFor = Exception.class)
    public void setStatusKeepInfo(Long assetId, String status, String transactionType, String remark) {
        Asset asset = requireScoped(assetId);
        finishRepairInternal(assetId, status, transactionType, remark, true, asset.getKeeper(), asset.getDept());
    }

    @Transactional(rollbackFor = Exception.class)
    public void finishRepair(Long assetId, String status, String transactionType, String remark, boolean keepKeeper) {
        Asset asset = requireScoped(assetId);
        finishRepairInternal(assetId, status, transactionType, remark, keepKeeper, keepKeeper ? asset.getKeeper() : null,
                keepKeeper ? asset.getDept() : null);
    }

    private void finishRepairInternal(Long assetId, String status, String transactionType, String remark,
                                      boolean keepKeeper, String fromUser, String fromDept) {
        Asset asset = requireScoped(assetId);
        String before = asset.getStatus();
        asset.setStatus(status);
        if (!keepKeeper) { asset.setKeeper(null); asset.setKeeperPersonId(null); }
        assetMapper.updateById(asset);
        AssetTransaction tx = newTx(assetId, transactionType, before, status);
        tx.setFromUser(fromUser);
        tx.setFromDept(fromDept);
        tx.setToUser(keepKeeper ? fromUser : null);
        tx.setToDept(keepKeeper ? fromDept : null);
        tx.setApplyDate(LocalDate.now());
        tx.setHandleDate(LocalDate.now());
        tx.setRemark(remark);
        transactionMapper.insert(tx);
    }

    public void save(Asset asset) {
        Asset existing = requireScoped(asset.getId());
        asset.setStatus(existing.getStatus());
        asset.setStatusId(existing.getStatusId());
        asset.setKeeper(existing.getKeeper());
        asset.setKeeperPersonId(existing.getKeeperPersonId());
        asset.setDept(existing.getDept());
        asset.setDeleted(existing.getDeleted());
        assetMapper.updateById(asset);
    }

    public void remove(Long id) {
        requireScoped(id);
        assetMapper.deleteById(id);
    }

    public java.util.List<Asset> allForExport() {
        List<Asset> list = new ArrayList<>(dataScope.visibleAssets());
        sortAssetNos(list);
        return list;
    }

    /** 领用部门下拉选项：取自资产表真实 dept 值（按数据权限可见范围去重）。 */
    public List<String> listDepts() {
        Set<String> values = new java.util.TreeSet<>();
        for (Asset asset : dataScope.visibleAssets()) {
            String dept = asset.getDept();
            if (dept != null && !dept.isBlank()) values.add(dept.trim());
        }
        return new ArrayList<>(values);
    }

    public String nextAssetNo(Long categoryId) {
        String prefix = "ZC";
        String candidate;
        do {
            candidate = prefix + LocalDate.now().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE)
                    + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        } while (assetMapper.selectCount(new LambdaQueryWrapper<Asset>().eq(Asset::getAssetNo, candidate)) > 0);
        return candidate;
    }

    private String generateAssetNo(Long categoryId) {
        AssetCodeRule rule = codeRuleMapper.selectOne(new LambdaQueryWrapper<AssetCodeRule>()
                .eq(AssetCodeRule::getCategoryId, categoryId)
                .eq(AssetCodeRule::getStatus, "active")
                .orderByAsc(AssetCodeRule::getSortOrder)
                .last("LIMIT 1"));
        String prefix = rule != null && rule.getPrefixCode() != null && !rule.getPrefixCode().isBlank()
                ? rule.getPrefixCode() : "ZC";
        int max = 0;
        for (Asset existing : assetMapper.selectList(new LambdaQueryWrapper<Asset>()
                .likeRight(Asset::getAssetNo, prefix))) {
            String no = existing.getAssetNo();
            if (no == null || !no.startsWith(prefix)) continue;
            String suffix = no.substring(prefix.length());
            if (suffix.isEmpty()) continue;
            boolean digits = true;
            for (char ch : suffix.toCharArray()) {
                if (!Character.isDigit(ch)) { digits = false; break; }
            }
            if (!digits) continue;
            try { max = Math.max(max, Integer.parseInt(suffix)); } catch (NumberFormatException ignored) { }
        }
        return prefix + String.format("%04d", max + 1);
    }

    private AssetTransaction newTx(Long assetId, String type, String from, String to) {
        return newTx(assetId, type, from, to, false);
    }

    private AssetTransaction newTx(Long assetId, String type, String from, String to, boolean pending) {
        AssetTransaction tx = new AssetTransaction();
        tx.setAssetId(assetId);
        tx.setTransactionType(type);
        tx.setFromStatus(from);
        tx.setToStatus(to);
        tx.setStatus(pending ? "pending" : "completed");
        tx.setApprovalStatus(pending ? "pending" : "approved");
        tx.setQuantity(1);
        tx.setHandler(operator());
        if (!pending) {
            tx.setApprover(operator());
            tx.setApprovalDate(LocalDate.now());
        }
        return tx;
    }

    private void applyTransaction(AssetTransaction tx) {
        Asset asset = require(tx.getAssetId());
        String type = tx.getTransactionType();
        if ("借用".equals(type)) {
            asset.setStatus(tx.getToStatus());
            if (tx.getToUser() != null) asset.setKeeper(tx.getToUser());
            asset.setKeeperPersonId(tx.getToPersonId());
            if (tx.getToDept() != null) asset.setDept(tx.getToDept());
            if (tx.getToOrg() != null) asset.setOrgId(tx.getToOrg());
        } else if ("归还".equals(type)) {
            asset.setStatus(STATUS_IN_STOCK);
            asset.setKeeper(null);
            asset.setKeeperPersonId(null);
            if (tx.getToDept() != null && !tx.getToDept().isBlank()) asset.setDept(tx.getToDept());
        } else if ("转让".equals(type)) {
            if (tx.getToOrg() != null) asset.setOrgId(tx.getToOrg());
            if (tx.getToUser() != null) asset.setKeeper(tx.getToUser());
            asset.setKeeperPersonId(tx.getToPersonId());
            if (tx.getToDept() != null) asset.setDept(tx.getToDept());
        }
        assetMapper.updateById(asset);
    }

    private static boolean crossOrg(Long assetOrg, Long targetOrg) {
        LoginUser user = SecurityUtils.currentUser();
        if (user == null || SecurityUtils.isAdmin()) return false;
        if (user.getOrgId() != null && assetOrg != null && !user.getOrgId().equals(assetOrg)) return true;
        return targetOrg != null && assetOrg != null && !targetOrg.equals(assetOrg);
    }

    private static String operator() {
        LoginUser user = SecurityUtils.currentUser();
        return user == null ? "system" : (user.getName() == null ? user.getUsername() : user.getName());
    }
}
