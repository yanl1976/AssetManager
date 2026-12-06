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
import com.tedri.assetmanager.mapper.AssetCodeRuleMapper;
import com.tedri.assetmanager.mapper.AssetMapper;
import com.tedri.assetmanager.mapper.AssetTransactionMapper;
import com.tedri.assetmanager.security.DataScopeService;
import com.tedri.assetmanager.security.LoginUser;
import com.tedri.assetmanager.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
public class AssetService {
    public static final String STATUS_IN_STOCK = "在库";
    public static final String STATUS_IN_USE = "在用";
    public static final String STATUS_BORROWED = "已借出";
    public static final String STATUS_REPAIRING = "维修中";
    public static final String STATUS_SCRAPPED = "已报废";
    public static final String STATUS_ABANDONED = "已废弃";
    public static final String STATUS_DISPOSED = "已处置";

    private final AssetMapper assetMapper;
    private final AssetTransactionMapper transactionMapper;
    private final AssetCodeRuleMapper codeRuleMapper;
    private final DataScopeService dataScope;

    public AssetService(AssetMapper assetMapper, AssetTransactionMapper transactionMapper,
                        AssetCodeRuleMapper codeRuleMapper, DataScopeService dataScope) {
        this.assetMapper = assetMapper;
        this.transactionMapper = transactionMapper;
        this.codeRuleMapper = codeRuleMapper;
        this.dataScope = dataScope;
    }

    public IPage<Asset> page(long current, long size, String keyword, String status, Long orgId, Long categoryId,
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
        wrapper.orderByDesc(Asset::getId);
        return assetMapper.selectPage(new Page<>(current, size), wrapper);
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
        tx.setToUser(request.getToUser());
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
        tx.setHandler(operator());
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
        tx.setToUser(request.getToUser());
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
    public void reviewTransaction(Requests.ApprovalReviewRequest request) {
        AssetTransaction tx = transactionMapper.selectById(request.getId());
        if (tx == null) throw new BusinessException(ErrorCode.NOT_FOUND, "审批流水不存在");
        requireScoped(tx.getAssetId());
        if (!"pending".equals(tx.getApprovalStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "该流水已审批");
        }
        boolean approved = Boolean.TRUE.equals(request.getApproved());
        tx.setApprovalStatus(approved ? "approved" : "rejected");
        tx.setStatus(approved ? "completed" : "rejected");
        tx.setApprover(request.getReviewer() == null ? operator() : request.getReviewer());
        tx.setApprovalDate(request.getReviewDate() == null ? LocalDate.now() : request.getReviewDate());
        tx.setApprovalRemark(request.getReviewRemark());
        tx.setHandleDate(approved ? LocalDate.now() : null);
        transactionMapper.updateById(tx);
        if (approved) applyTransaction(tx);
    }

    @Transactional(rollbackFor = Exception.class)
    public void setStatus(Long assetId, String status, String transactionType, String remark) {
        finishRepair(assetId, status, transactionType, remark, false);
    }

    @Transactional(rollbackFor = Exception.class)
    public void finishRepair(Long assetId, String status, String transactionType, String remark, boolean keepKeeper) {
        Asset asset = requireScoped(assetId);
        String before = asset.getStatus();
        asset.setStatus(status);
        if (!keepKeeper) asset.setKeeper(null);
        assetMapper.updateById(asset);
        AssetTransaction tx = newTx(assetId, transactionType, before, status);
        tx.setApplyDate(LocalDate.now());
        tx.setHandleDate(LocalDate.now());
        tx.setRemark(remark);
        transactionMapper.insert(tx);
    }

    public void save(Asset asset) {
        assetMapper.updateById(asset);
    }

    public void remove(Long id) {
        requireScoped(id);
        assetMapper.deleteById(id);
    }

    public java.util.List<Asset> allForExport() {
        return dataScope.visibleAssets();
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
            if (tx.getToOrg() != null) asset.setOrgId(tx.getToOrg());
        } else if ("归还".equals(type)) {
            asset.setStatus(STATUS_IN_STOCK);
            asset.setKeeper(null);
        } else if ("转让".equals(type)) {
            if (tx.getToOrg() != null) asset.setOrgId(tx.getToOrg());
            if (tx.getToUser() != null) asset.setKeeper(tx.getToUser());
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
