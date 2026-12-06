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
import com.tedri.assetmanager.mapper.AssetTransactionMapper;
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
    private final AssetTransactionMapper transactionMapper;
    private final AssetMapper assetMapper;
    private final AssetService assetService;
    private final DataScopeService dataScope;

    public OperationService(AssetRepairMapper repairMapper, ScrapApplicationMapper scrapMapper,
                            ToolExchangeMapper exchangeMapper, AssetTransactionMapper transactionMapper,
                            AssetMapper assetMapper, AssetService assetService, DataScopeService dataScope) {
        this.repairMapper = repairMapper;
        this.scrapMapper = scrapMapper;
        this.exchangeMapper = exchangeMapper;
        this.transactionMapper = transactionMapper;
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
            item.setApplicant(tx.getToUser() != null ? tx.getToUser() : tx.getHandler());
            item.setApplyDate(tx.getApplyDate());
            item.setAssetId(tx.getAssetId());
            item.setSummary(tx.getFromStatus() + " → " + tx.getToStatus()
                    + (tx.getToUser() == null ? "" : " / " + tx.getToUser())
                    + (tx.getRemark() == null ? "" : " / " + tx.getRemark()));
            fillAssetInfo(item, tx.getAssetId());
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
            fillAssetInfo(item, application.getAssetId());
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
            fillAssetInfo(item, exchange.getOldAssetId());
            items.add(item);
        }
        return items;
    }

    /** 已审批记录：借用/归还流水（已通过/已拒绝）+ 报废申请 + 以旧换新，最多 50 条。 */
    public List<Requests.ApprovalItem> approvedApprovals() {
        List<Requests.ApprovalItem> items = new ArrayList<>();
        LambdaQueryWrapper<AssetTransaction> txWrapper = new LambdaQueryWrapper<>();
        txWrapper.notIn(AssetTransaction::getApprovalStatus, "pending")
                .in(AssetTransaction::getTransactionType, "借用", "归还", "转让")
                .orderByDesc(AssetTransaction::getApprovalDate, AssetTransaction::getId)
                .last("limit 50");
        dataScope.applyTransactionWrapper(txWrapper);
        for (AssetTransaction tx : transactionMapper.selectList(txWrapper)) {
            Requests.ApprovalItem item = new Requests.ApprovalItem();
            item.setType("transaction");
            item.setId(tx.getId());
            item.setTitle(tx.getTransactionType());
            item.setApplicant(tx.getToUser() != null ? tx.getToUser() : tx.getFromUser());
            item.setResult("approved".equals(tx.getApprovalStatus()) ? "已通过" : "已拒绝");
            item.setReviewer(tx.getApprover());
            item.setSummary(tx.getApprovalRemark());
            item.setApprovalDate(tx.getApprovalDate());
            item.setAssetId(tx.getAssetId());
            fillAssetInfo(item, tx.getAssetId());
            items.add(item);
        }
        for (ScrapApplication application : scrapApplicationsFinished()) {
            Requests.ApprovalItem item = new Requests.ApprovalItem();
            item.setType("scrap");
            item.setId(application.getId());
            item.setTitle("报废申请");
            item.setApplicant(application.getApplicant());
            item.setApplyDate(application.getApplyDate());
            item.setResult("approved".equals(application.getStatus()) ? "已通过"
                    : ("rejected".equals(application.getStatus()) ? "已拒绝" : "已处置"));
            item.setReviewer(application.getReviewer());
            item.setApprovalDate(application.getReviewDate());
            item.setAssetId(application.getAssetId());
            fillAssetInfo(item, application.getAssetId());
            items.add(item);
        }
        for (ToolExchange exchange : exchangesFinished()) {
            Requests.ApprovalItem item = new Requests.ApprovalItem();
            item.setType("exchange");
            item.setId(exchange.getId());
            item.setTitle("以旧换新");
            item.setApplicant(exchange.getApplicant());
            item.setApplyDate(exchange.getApplyDate());
            item.setResult("approved".equals(exchange.getStatus()) ? "已通过" : "已拒绝");
            item.setReviewer(exchange.getReviewer());
            item.setApprovalDate(exchange.getReviewDate());
            item.setAssetId(exchange.getOldAssetId());
            fillAssetInfo(item, exchange.getOldAssetId());
            items.add(item);
        }
        items.sort((a, b) -> {
            if (a.getApprovalDate() == null) return 1;
            if (b.getApprovalDate() == null) return -1;
            return b.getApprovalDate().compareTo(a.getApprovalDate());
        });
        return items;
    }

    private List<ScrapApplication> scrapApplicationsFinished() {
        LambdaQueryWrapper<ScrapApplication> wrapper = new LambdaQueryWrapper<>();
        wrapper.in(ScrapApplication::getStatus, "approved", "rejected", "disposed")
                .orderByDesc(ScrapApplication::getReviewDate, ScrapApplication::getId)
                .last("limit 50");
        applyAssetScope(wrapper, ScrapApplication::getAssetId, ScrapApplication::getId);
        return scrapMapper.selectList(wrapper);
    }

    private List<ToolExchange> exchangesFinished() {
        LambdaQueryWrapper<ToolExchange> wrapper = new LambdaQueryWrapper<>();
        wrapper.in(ToolExchange::getStatus, "approved", "rejected")
                .orderByDesc(ToolExchange::getReviewDate, ToolExchange::getId)
                .last("limit 50");
        applyAssetScope(wrapper, ToolExchange::getOldAssetId, ToolExchange::getId);
        return exchangeMapper.selectList(wrapper);
    }

    private void fillAssetInfo(Requests.ApprovalItem item, Long assetId) {
        if (assetId == null) return;
        Asset asset = assetMapper.selectById(assetId);
        if (asset == null) return;
        item.setAssetNo(asset.getAssetNo());
        item.setAssetName(asset.getName());
    }

    /** 管理员删除审批记录：变动流水作废留痕（不物理删除、不回滚资产）；报废/以旧换新仍逻辑删除。 */
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteApproval(Long id) {
        AssetTransaction tx = transactionMapper.selectById(id);
        if (tx != null) {
            voidTransaction(tx, "管理员删除审批记录");
            return true;
        }
        if (scrapMapper.deleteById(id) > 0) return true;
        return exchangeMapper.deleteById(id) > 0;
    }

    /** 清空变动记录：全部作废留痕，保留原内容与资产当前状态，不物理删除。 */
    @Transactional(rollbackFor = Exception.class)
    public void voidAllTransactions() {
        for (AssetTransaction tx : transactionMapper.selectList(new LambdaQueryWrapper<AssetTransaction>())) {
            voidTransaction(tx, "管理员清空变动记录");
        }
    }

    /** 作废单条流水：status=void + deleted=1（物理行保留），审批意见追加留痕。 */
    private void voidTransaction(AssetTransaction tx, String reason) {
        String trace = reason + "，流水作废（原内容保留，资产状态不回滚）；操作人：" + operator()
                + "；日期：" + LocalDate.now();
        String prev = tx.getApprovalRemark();
        tx.setApprovalRemark((prev == null || prev.isBlank() ? "" : prev + "；") + trace);
        tx.setStatus("void");
        tx.setDeleted(1);
        transactionMapper.updateById(tx);
    }

    @Transactional(rollbackFor = Exception.class)
    public String reviewApproval(Requests.ApprovalReviewRequest request) {
        if ("transaction".equals(request.getType())) {
            return assetService.reviewTransaction(request);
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
        return null;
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
                AssetService.STATUS_DISPOSED).contains(asset.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "当前资产状态不可送修：" + asset.getStatus());
        }
        assetService.setStatusKeepInfo(request.getAssetId(), AssetService.STATUS_REPAIRING,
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
        Asset asset = assetService.requireScoped(repair.getAssetId());
        if ("failed".equals(result)) {
            // 旧系统语义：无法修复时写「维修」流水，人员-部门关联写入流水供追溯
            assetService.setStatusKeepInfo(repair.getAssetId(), AssetService.STATUS_REPAIRING,
                    "维修", "维修失败：" + (request.getRepairResultDesc() == null ? "" : request.getRepairResultDesc()));
            return;
        }
        boolean toUse = "return".equalsIgnoreCase(request.getAfterRepair())
                && asset.getKeeper() != null && !asset.getKeeper().isBlank();
        assetService.finishRepair(repair.getAssetId(),
                toUse ? AssetService.STATUS_BORROWED : AssetService.STATUS_IN_STOCK,
                "维修", request.getRepairResultDesc(), toUse);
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

    /** 撤销报废申请（仅待审批可撤销）。 */
    @Transactional(rollbackFor = Exception.class)
    public void cancelScrap(Long id) {
        ScrapApplication application = scrapMapper.selectById(id);
        if (application == null) throw new BusinessException(ErrorCode.NOT_FOUND, "报废申请不存在");
        if (!"pending".equals(application.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "已处理的申请不可撤销");
        }
        scrapMapper.deleteById(id);
    }

    public List<Asset> scrapWarehouse(String status) {
        LambdaQueryWrapper<Asset> wrapper = new LambdaQueryWrapper<>();
        if (status != null && !status.isBlank()) {
            wrapper.eq(Asset::getStatus, status);
        } else {
            wrapper.in(Asset::getStatus, List.of(AssetService.STATUS_SCRAPPED,
                    AssetService.STATUS_DISPOSED));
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
        for (Long id : parseIds(request.getOldAssetIds())) assetService.requireScoped(id);
        ToolExchange exchange = new ToolExchange();
        exchange.setOldAssetId(request.getOldAssetId());
        exchange.setNewAssetId(request.getNewAssetId());
        exchange.setOldAssetIds(request.getOldAssetIds());
        exchange.setNewItemIds(request.getNewItemIds());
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
        if (Boolean.TRUE.equals(request.getApproved())) {
            Set<Long> oldIds = new java.util.LinkedHashSet<>();
            if (exchange.getOldAssetId() != null) oldIds.add(exchange.getOldAssetId());
            oldIds.addAll(parseIds(exchange.getOldAssetIds()));
            for (Long oldId : oldIds) {
                assetService.setStatus(oldId, AssetService.STATUS_DISPOSED, "以旧换新", exchange.getReason());
            }
        }
    }

    /** 解析逗号分隔的 ID 字符串，忽略空白和非法值。 */
    private static java.util.List<Long> parseIds(String ids) {
        java.util.List<Long> result = new java.util.ArrayList<>();
        if (ids == null || ids.isBlank()) return result;
        for (String part : ids.split("[,，]")) {
            try {
                String v = part.trim();
                if (!v.isEmpty()) result.add(Long.valueOf(v));
            } catch (NumberFormatException ignored) { /* 跳过非法值 */ }
        }
        return result;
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
