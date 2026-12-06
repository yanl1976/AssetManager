package com.tedri.assetmanager.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tedri.assetmanager.common.BusinessException;
import com.tedri.assetmanager.common.ErrorCode;
import com.tedri.assetmanager.dto.Requests;
import com.tedri.assetmanager.entity.Asset;
import com.tedri.assetmanager.entity.AssetRepair;
import com.tedri.assetmanager.entity.AssetTransaction;
import com.tedri.assetmanager.entity.ScrapApplication;
import com.tedri.assetmanager.entity.ToolExchange;
import com.tedri.assetmanager.mapper.AssetMapper;
import com.tedri.assetmanager.mapper.AssetRepairMapper;
import com.tedri.assetmanager.mapper.ScrapApplicationMapper;
import com.tedri.assetmanager.mapper.ToolExchangeMapper;
import com.tedri.assetmanager.security.DataScopeService;
import com.tedri.assetmanager.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
public class OperationService {
    private final AssetRepairMapper repairMapper;
    private final ScrapApplicationMapper scrapMapper;
    private final ToolExchangeMapper exchangeMapper;
    private final AssetMapper assetMapper;
    private final AssetService assetService;
    private final DataScopeService dataScope;

    public OperationService(AssetRepairMapper repairMapper, ScrapApplicationMapper scrapMapper,
                            ToolExchangeMapper exchangeMapper, AssetMapper assetMapper,
                            AssetService assetService, DataScopeService dataScope) {
        this.repairMapper = repairMapper;
        this.scrapMapper = scrapMapper;
        this.exchangeMapper = exchangeMapper;
        this.assetMapper = assetMapper;
        this.assetService = assetService;
        this.dataScope = dataScope;
    }

    public List<Requests.ApprovalItem> pendingApprovals() {
        List<Requests.ApprovalItem> items = new ArrayList<>();
        for (AssetTransaction tx : assetService.pendingTransactions()) {
            Requests.ApprovalItem item = new Requests.ApprovalItem();
            item.setType("transaction");
            item.setId(tx.getId());
            item.setTitle(tx.getTransactionType());
            item.setApplicant(tx.getHandler());
            item.setApplyDate(tx.getApplyDate());
            item.setAssetId(tx.getAssetId());
            item.setSummary(tx.getFromStatus() + " → " + tx.getToStatus()
                    + (tx.getToUser() == null ? "" : " / " + tx.getToUser())
                    + (tx.getRemark() == null ? "" : " / " + tx.getRemark()));
            items.add(item);
        }
        for (ScrapApplication application : scrapApplications("pending")) {
            Requests.ApprovalItem item = new Requests.ApprovalItem();
            item.setType("scrap");
            item.setId(application.getId());
            item.setTitle("报废申请");
            item.setApplicant(application.getApplicant());
            item.setApplyDate(application.getApplyDate());
            item.setAssetId(application.getAssetId());
            item.setSummary(application.getScrapReason());
            items.add(item);
        }
        for (ToolExchange exchange : exchanges("pending")) {
            Requests.ApprovalItem item = new Requests.ApprovalItem();
            item.setType("exchange");
            item.setId(exchange.getId());
            item.setTitle("以旧换新");
            item.setApplicant(exchange.getApplicant());
            item.setApplyDate(exchange.getApplyDate());
            item.setAssetId(exchange.getOldAssetId());
            item.setSummary(exchange.getReason());
            items.add(item);
        }
        return items;
    }

    @Transactional(rollbackFor = Exception.class)
    public void reviewApproval(Requests.ApprovalReviewRequest request) {
        if ("transaction".equals(request.getType())) {
            assetService.reviewTransaction(request);
        } else if ("scrap".equals(request.getType())) {
            Requests.ScrapReviewRequest review = new Requests.ScrapReviewRequest();
            review.setId(request.getId());
            review.setApproved(request.getApproved());
            review.setReviewer(request.getReviewer());
            review.setReviewDate(request.getReviewDate());
            review.setReviewRemark(request.getReviewRemark());
            review.setDisposalMethod(request.getDisposalMethod());
            review.setDisposalDate(request.getDisposalDate());
            review.setDisposalRemark(request.getDisposalRemark());
            reviewScrap(review);
        } else if ("exchange".equals(request.getType())) {
            Requests.ExchangeReviewRequest review = new Requests.ExchangeReviewRequest();
            review.setId(request.getId());
            review.setApproved(request.getApproved());
            review.setReviewer(request.getReviewer());
            review.setReviewDate(request.getReviewDate());
            review.setReviewRemark(request.getReviewRemark());
            reviewExchange(review);
        } else {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持的审批类型：" + request.getType());
        }
    }

    public List<AssetRepair> repairs(Long assetId) {
        LambdaQueryWrapper<AssetRepair> wrapper = new LambdaQueryWrapper<>();
        if (assetId != null) wrapper.eq(AssetRepair::getAssetId, assetId);
        applyAssetScope(wrapper, AssetRepair::getAssetId, AssetRepair::getId);
        wrapper.orderByDesc(AssetRepair::getRepairDate, AssetRepair::getId);
        return repairMapper.selectList(wrapper);
    }

    public Long saveRepair(AssetRepair repair) {
        assetService.requireScoped(repair.getAssetId());
        if (repair.getId() == null) {
            repairMapper.insert(repair);
        } else {
            repairMapper.updateById(repair);
        }
        return repair.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long startRepair(Requests.RepairStartRequest request) {
        Asset asset = assetService.requireScoped(request.getAssetId());
        if (List.of(AssetService.STATUS_REPAIRING, AssetService.STATUS_SCRAPPED,
                AssetService.STATUS_ABANDONED, AssetService.STATUS_DISPOSED).contains(asset.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "当前资产状态不可送修：" + asset.getStatus());
        }
        assetService.setStatus(request.getAssetId(), AssetService.STATUS_REPAIRING,
                "送修", request.getRepairDesc());
        AssetRepair repair = new AssetRepair();
        repair.setAssetId(request.getAssetId());
        repair.setRepairType(request.getRepairType());
        repair.setRepairDate(request.getRepairDate() == null ? LocalDate.now() : request.getRepairDate());
        repair.setRepairDesc(request.getRepairDesc());
        repair.setHandler(request.getHandler() == null ? operator() : request.getHandler());
        repair.setRepairMethod(request.getRepairMethod());
        repair.setRepairVendor(request.getRepairVendor());
        repair.setAttachments(request.getAttachments());
        repair.setRepairResult("pending");
        repairMapper.insert(repair);
        return repair.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void finishRepair(Requests.RepairFinishRequest request) {
        AssetRepair repair = repairMapper.selectById(request.getId());
        if (repair == null) throw new BusinessException(ErrorCode.NOT_FOUND, "维修记录不存在");
        if (!"pending".equals(repair.getRepairResult())) {
            throw new BusinessException(ErrorCode.CONFLICT, "该维修记录已处理");
        }
        String result = request.getRepairResult();
        if (!"completed".equals(result) && !"failed".equals(result)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "维修结果必须为 completed 或 failed");
        }
        repair.setRepairResult(result);
        repair.setRepairCost(request.getRepairCost());
        repair.setAfterRepair(request.getAfterRepair());
        repair.setRepairResultDesc(request.getRepairResultDesc());
        repair.setRepairCompleteDate(request.getRepairCompleteDate() == null ? LocalDate.now() : request.getRepairCompleteDate());
        if (request.getAttachments() != null && !request.getAttachments().isBlank()) {
            repair.setAttachments(request.getAttachments());
        }
        repairMapper.updateById(repair);
        if ("failed".equals(result)) return;
        Asset asset = assetService.requireScoped(repair.getAssetId());
        boolean toUse = "return".equalsIgnoreCase(request.getAfterRepair())
                && asset.getKeeper() != null && !asset.getKeeper().isBlank();
        assetService.finishRepair(repair.getAssetId(),
                toUse ? AssetService.STATUS_IN_USE : AssetService.STATUS_IN_STOCK,
                toUse ? "维修领用" : "维修入库", request.getRepairResultDesc(), toUse);
    }

    public void deleteRepair(Long id) {
        repairMapper.deleteById(id);
    }

    public List<ScrapApplication> scrapApplications(String status) {
        LambdaQueryWrapper<ScrapApplication> wrapper = new LambdaQueryWrapper<>();
        if (status != null && !status.isBlank()) wrapper.eq(ScrapApplication::getStatus, status);
        applyAssetScope(wrapper, ScrapApplication::getAssetId, ScrapApplication::getId);
        wrapper.orderByDesc(ScrapApplication::getId);
        return scrapMapper.selectList(wrapper);
    }

    public List<Asset> scrapWarehouse(String status) {
        LambdaQueryWrapper<Asset> wrapper = new LambdaQueryWrapper<>();
        if (status != null && !status.isBlank()) {
            wrapper.eq(Asset::getStatus, status);
        } else {
            wrapper.in(Asset::getStatus, List.of(AssetService.STATUS_SCRAPPED,
                    AssetService.STATUS_ABANDONED, AssetService.STATUS_DISPOSED));
        }
        dataScope.applyAssetWrapper(wrapper, null, null);
        wrapper.orderByDesc(Asset::getId);
        return assetMapper.selectList(wrapper);
    }

    @Transactional(rollbackFor = Exception.class)
    public void disposeScrap(Requests.DisposeRequest request) {
        ScrapApplication application = scrapMapper.selectById(request.getApplicationId());
        if (application == null) throw new BusinessException(ErrorCode.NOT_FOUND, "报废申请不存在");
        if (!"approved".equals(application.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "仅已批准报废申请可处置");
        }
        application.setStatus("disposed");
        application.setDisposalMethod(request.getDisposalMethod());
        application.setDisposalDate(request.getDisposalDate() == null ? LocalDate.now() : request.getDisposalDate());
        application.setDisposalRemark(request.getDisposalRemark());
        scrapMapper.updateById(application);
        assetService.setStatus(application.getAssetId(), AssetService.STATUS_DISPOSED,
                "处置", request.getDisposalRemark());
    }

    @Transactional(rollbackFor = Exception.class)
    public Long applyScrap(Requests.ScrapRequest request) {
        assetService.requireScoped(request.getAssetId());
        ScrapApplication application = new ScrapApplication();
        application.setAssetId(request.getAssetId());
        application.setApplicant(request.getApplicant() == null ? operator() : request.getApplicant());
        application.setApplyDate(request.getApplyDate() == null ? LocalDate.now() : request.getApplyDate());
        application.setScrapReason(request.getScrapReason());
        application.setAssetCondition(request.getAssetCondition());
        application.setStatus("pending");
        scrapMapper.insert(application);
        return application.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void reviewScrap(Requests.ScrapReviewRequest request) {
        ScrapApplication application = scrapMapper.selectById(request.getId());
        if (application == null) throw new BusinessException(ErrorCode.NOT_FOUND, "报废申请不存在");
        if (!"pending".equals(application.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "该申请已处理");
        }
        application.setReviewer(request.getReviewer() == null ? operator() : request.getReviewer());
        application.setReviewDate(request.getReviewDate() == null ? LocalDate.now() : request.getReviewDate());
        application.setReviewRemark(request.getReviewRemark());
        application.setDisposalMethod(request.getDisposalMethod());
        application.setDisposalDate(request.getDisposalDate());
        application.setDisposalRemark(request.getDisposalRemark());
        application.setStatus(Boolean.TRUE.equals(request.getApproved()) ? "approved" : "rejected");
        scrapMapper.updateById(application);
        if (Boolean.TRUE.equals(request.getApproved())) {
            assetService.setStatus(application.getAssetId(), AssetService.STATUS_SCRAPPED,
                    "报废", application.getScrapReason());
        }
    }

    public List<ToolExchange> exchanges(String status) {
        LambdaQueryWrapper<ToolExchange> wrapper = new LambdaQueryWrapper<>();
        if (status != null && !status.isBlank()) wrapper.eq(ToolExchange::getStatus, status);
        applyAssetScope(wrapper, ToolExchange::getOldAssetId, ToolExchange::getId);
        wrapper.orderByDesc(ToolExchange::getId);
        return exchangeMapper.selectList(wrapper);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long applyExchange(Requests.ExchangeRequest request) {
        if (request.getOldAssetId() != null) assetService.requireScoped(request.getOldAssetId());
        if (request.getNewAssetId() != null) assetService.requireScoped(request.getNewAssetId());
        ToolExchange exchange = new ToolExchange();
        exchange.setOldAssetId(request.getOldAssetId());
        exchange.setNewAssetId(request.getNewAssetId());
        exchange.setNewItemId(request.getNewItemId());
        exchange.setNewItemName(request.getNewItemName());
        exchange.setApplicant(request.getApplicant() == null ? operator() : request.getApplicant());
        exchange.setApplyDate(request.getApplyDate() == null ? LocalDate.now() : request.getApplyDate());
        exchange.setReason(request.getReason());
        exchange.setOldWearLevel(request.getOldWearLevel());
        exchange.setStatus("pending");
        exchangeMapper.insert(exchange);
        return exchange.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void reviewExchange(Requests.ExchangeReviewRequest request) {
        ToolExchange exchange = exchangeMapper.selectById(request.getId());
        if (exchange == null) throw new BusinessException(ErrorCode.NOT_FOUND, "以旧换新申请不存在");
        if (!"pending".equals(exchange.getStatus())) throw new BusinessException(ErrorCode.CONFLICT, "该申请已处理");
        exchange.setReviewer(request.getReviewer() == null ? operator() : request.getReviewer());
        exchange.setReviewDate(request.getReviewDate() == null ? LocalDate.now() : request.getReviewDate());
        exchange.setReviewRemark(request.getReviewRemark());
        exchange.setStatus(Boolean.TRUE.equals(request.getApproved()) ? "approved" : "rejected");
        exchangeMapper.updateById(exchange);
        if (Boolean.TRUE.equals(request.getApproved()) && exchange.getOldAssetId() != null) {
            assetService.setStatus(exchange.getOldAssetId(), AssetService.STATUS_DISPOSED,
                    "以旧换新", exchange.getReason());
        }
    }

    private <T> void applyAssetScope(LambdaQueryWrapper<T> wrapper,
                                     com.baomidou.mybatisplus.core.toolkit.support.SFunction<T, ?> assetColumn,
                                     com.baomidou.mybatisplus.core.toolkit.support.SFunction<T, ?> denyColumn) {
        Set<Long> assetIds = dataScope.visibleAssetIds();
        if (assetIds == null) return;
        if (assetIds.isEmpty()) {
            wrapper.eq(denyColumn, -1L);
        } else {
            wrapper.in(assetColumn, assetIds);
        }
    }

    private static String operator() {
        var user = SecurityUtils.currentUser();
        return user == null ? "system" : (user.getName() == null ? user.getUsername() : user.getName());
    }
}
