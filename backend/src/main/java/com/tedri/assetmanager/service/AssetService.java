package com.tedri.assetmanager.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tedri.assetmanager.common.BusinessException;
import com.tedri.assetmanager.common.ErrorCode;
import com.tedri.assetmanager.dto.Requests;
import com.tedri.assetmanager.entity.Asset;
import com.tedri.assetmanager.entity.AssetTransaction;
import com.tedri.assetmanager.mapper.AssetMapper;
import com.tedri.assetmanager.mapper.AssetTransactionMapper;
import com.tedri.assetmanager.security.LoginUser;
import com.tedri.assetmanager.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.UUID;

@Service
public class AssetService {
    public static final String STATUS_IN_STOCK = "在库";
    public static final String STATUS_BORROWED = "已借出";
    public static final String STATUS_SCRAPPED = "已报废";
    public static final String STATUS_DISPOSED = "已处置";

    private final AssetMapper assetMapper;
    private final AssetTransactionMapper transactionMapper;

    public AssetService(AssetMapper assetMapper, AssetTransactionMapper transactionMapper) {
        this.assetMapper = assetMapper;
        this.transactionMapper = transactionMapper;
    }

    public IPage<Asset> page(long current, long size, String keyword, String status, Long orgId, Long categoryId) {
        LambdaQueryWrapper<Asset> wrapper = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w.like(Asset::getAssetNo, keyword)
                    .or().like(Asset::getName, keyword)
                    .or().like(Asset::getSerialNo, keyword)
                    .or().like(Asset::getKeeper, keyword));
        }
        if (status != null && !status.isBlank()) {
            wrapper.eq(Asset::getStatus, status);
        }
        if (orgId != null) {
            wrapper.eq(Asset::getOrgId, orgId);
        }
        if (categoryId != null) {
            wrapper.eq(Asset::getCategoryId, categoryId);
        }
        applyDataScope(wrapper);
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

    @Transactional(rollbackFor = Exception.class)
    public Long create(Asset asset) {
        Long exists = assetMapper.selectCount(new LambdaQueryWrapper<Asset>()
                .eq(Asset::getAssetNo, asset.getAssetNo())
                .eq(Asset::getDeleted, 0));
        if (exists != null && exists > 0) {
            throw new BusinessException(ErrorCode.CONFLICT, "资产编号已存在");
        }
        if (asset.getStatus() == null || asset.getStatus().isBlank()) {
            asset.setStatus(STATUS_IN_STOCK);
        }
        asset.setId(null);
        assetMapper.insert(asset);
        return asset.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void borrow(Requests.AssetMoveRequest request) {
        Asset asset = require(request.getAssetId());
        String before = asset.getStatus();
        if (!STATUS_IN_STOCK.equals(before)) {
            throw new BusinessException(ErrorCode.CONFLICT, "仅「在库」资产可借用，当前状态：" + before);
        }
        Long originOrg = asset.getOrgId();
        asset.setStatus(STATUS_BORROWED);
        if (request.getToUser() != null) asset.setKeeper(request.getToUser());
        if (request.getToOrg() != null) asset.setOrgId(request.getToOrg());
        assetMapper.updateById(asset);
        AssetTransaction tx = newTx(asset.getId(), "借用", before, STATUS_BORROWED);
        tx.setFromOrg(request.getFromOrg() != null ? request.getFromOrg() : originOrg);
        tx.setToOrg(request.getToOrg());
        tx.setToUser(request.getToUser());
        tx.setApplyDate(request.getApplyDate() == null ? LocalDate.now() : request.getApplyDate());
        tx.setHandleDate(LocalDate.now());
        tx.setRemark(request.getRemark());
        transactionMapper.insert(tx);
    }

    @Transactional(rollbackFor = Exception.class)
    public void returnAsset(Requests.ReturnRequest request) {
        Asset asset = require(request.getAssetId());
        if (!STATUS_BORROWED.equals(asset.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "仅「已借出」资产可归还，当前状态：" + asset.getStatus());
        }
        asset.setStatus(STATUS_IN_STOCK);
        asset.setKeeper(null);
        assetMapper.updateById(asset);
        AssetTransaction tx = newTx(asset.getId(), "归还", STATUS_BORROWED, STATUS_IN_STOCK);
        tx.setHandler(operator());
        tx.setHandleDate(request.getHandleDate() == null ? LocalDate.now() : request.getHandleDate());
        tx.setRemark(request.getRemark());
        transactionMapper.insert(tx);
    }

    @Transactional(rollbackFor = Exception.class)
    public void transfer(Requests.AssetMoveRequest request) {
        Asset asset = require(request.getAssetId());
        String before = asset.getStatus();
        if (request.getToOrg() != null) asset.setOrgId(request.getToOrg());
        if (request.getToUser() != null) asset.setKeeper(request.getToUser());
        assetMapper.updateById(asset);
        AssetTransaction tx = newTx(asset.getId(), "转让", before, before);
        tx.setFromOrg(request.getFromOrg() != null ? request.getFromOrg() : asset.getOrgId());
        tx.setToOrg(request.getToOrg());
        tx.setToUser(request.getToUser());
        tx.setApplyDate(request.getApplyDate() == null ? LocalDate.now() : request.getApplyDate());
        tx.setRemark(request.getRemark());
        transactionMapper.insert(tx);
    }

    @Transactional(rollbackFor = Exception.class)
    public void setStatus(Long assetId, String status, String transactionType, String remark) {
        Asset asset = require(assetId);
        String before = asset.getStatus();
        asset.setStatus(status);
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
        require(id);
        assetMapper.deleteById(id);
    }

    public java.util.List<Asset> allForExport() {
        return assetMapper.selectList(new LambdaQueryWrapper<Asset>().orderByDesc(Asset::getId));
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

    private AssetTransaction newTx(Long assetId, String type, String from, String to) {
        AssetTransaction tx = new AssetTransaction();
        tx.setAssetId(assetId);
        tx.setTransactionType(type);
        tx.setFromStatus(from);
        tx.setToStatus(to);
        tx.setStatus("completed");
        tx.setApprovalStatus("approved");
        tx.setQuantity(1);
        tx.setHandler(operator());
        tx.setApprover(operator());
        tx.setApprovalDate(LocalDate.now());
        return tx;
    }

    private static String operator() {
        LoginUser user = SecurityUtils.currentUser();
        return user == null ? "system" : (user.getName() == null ? user.getUsername() : user.getName());
    }

    private static void applyDataScope(LambdaQueryWrapper<Asset> wrapper) {
        LoginUser user = SecurityUtils.currentUser();
        if (user == null || SecurityUtils.isAdmin()) {
            return;
        }
        if (user.getOrgIds().isEmpty() || user.getCategoryIds().isEmpty()) {
            wrapper.eq(Asset::getId, -1L);
            return;
        }
        wrapper.in(Asset::getOrgId, user.getOrgIds()).in(Asset::getCategoryId, user.getCategoryIds());
    }
}
