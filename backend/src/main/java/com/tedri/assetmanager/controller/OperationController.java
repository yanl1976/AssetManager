package com.tedri.assetmanager.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tedri.assetmanager.common.Result;
import com.tedri.assetmanager.dto.Requests;
import com.tedri.assetmanager.entity.Asset;
import com.tedri.assetmanager.entity.AssetRepair;
import com.tedri.assetmanager.entity.AssetTransaction;
import com.tedri.assetmanager.entity.ScrapApplication;
import com.tedri.assetmanager.entity.ToolExchange;
import com.tedri.assetmanager.mapper.AssetMapper;
import com.tedri.assetmanager.mapper.AssetTransactionMapper;
import com.tedri.assetmanager.security.DataScopeService;
import com.tedri.assetmanager.service.AssetService;
import com.tedri.assetmanager.service.OperationService;
import org.springframework.format.annotation.DateTimeFormat;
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

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/operations")
public class OperationController {
    private final AssetService assetService;
    private final OperationService operationService;
    private final AssetTransactionMapper transactionMapper;
    private final AssetMapper assetMapper;
    private final DataScopeService dataScope;

    public OperationController(AssetService assetService, OperationService operationService,
                               AssetTransactionMapper transactionMapper, AssetMapper assetMapper,
                               DataScopeService dataScope) {
        this.assetService = assetService;
        this.operationService = operationService;
        this.transactionMapper = transactionMapper;
        this.assetMapper = assetMapper;
        this.dataScope = dataScope;
    }

    @PostMapping("/borrow")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_asset_borrow')")
    public Result<Void> borrow(@RequestBody Requests.AssetMoveRequest request) {
        assetService.borrow(request);
        return Result.ok();
    }

    @PostMapping("/return")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_asset_return')")
    public Result<Void> returnAsset(@RequestBody Requests.ReturnRequest request) {
        assetService.returnAsset(request);
        return Result.ok();
    }

    @PostMapping("/transfer")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_asset_edit')")
    public Result<Void> transfer(@RequestBody Requests.AssetMoveRequest request) {
        assetService.transfer(request);
        return Result.ok();
    }

    @GetMapping("/approvals")
    public Result<List<Requests.ApprovalItem>> approvals() {
        return Result.ok(operationService.pendingApprovals());
    }

    @GetMapping("/approvals/approved")
    public Result<List<Requests.ApprovalItem>> approvedApprovals() {
        return Result.ok(operationService.approvedApprovals());
    }

    @DeleteMapping("/approvals/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> deleteApproval(@PathVariable Long id) {
        if (!operationService.deleteApproval(id)) {
            return Result.fail(404, "审批记录不存在");
        }
        return Result.ok();
    }

    @PostMapping("/approvals/review")
    @PreAuthorize("hasRole('ADMIN') or hasAnyAuthority('PERM_asset_borrow','PERM_asset_return','PERM_asset_scrap','PERM_tool_exchange')")
    public Result<String> reviewApproval(@RequestBody Requests.ApprovalReviewRequest request) {
        return Result.ok(operationService.reviewApproval(request));
    }

    /** 变动记录查询（兼容原有调用方，返回数组）。 */
    @GetMapping("/transactions")
    public Result<List<AssetTransaction>> transactions(
            @RequestParam(required = false) Long assetId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long orgId,
            @RequestParam(required = false) String keyword) {
        List<AssetTransaction> rows = transactionMapper.selectList(buildTransactionWrapper(assetId, from, to, orgId, keyword));
        fillAssetInfo(rows);
        return Result.ok(rows);
    }

    /** 变动记录分页查询（变动记录页专用）。 */
    @GetMapping("/transactions/page")
    public Result<IPage<AssetTransaction>> transactionsPage(
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") long size,
            @RequestParam(required = false) Long assetId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long orgId,
            @RequestParam(required = false) String keyword) {
        IPage<AssetTransaction> page = transactionMapper.selectPage(new Page<>(current, size),
                buildTransactionWrapper(assetId, from, to, orgId, keyword));
        fillAssetInfo(page.getRecords());
        return Result.ok(page);
    }

    private LambdaQueryWrapper<AssetTransaction> buildTransactionWrapper(Long assetId, LocalDate from, LocalDate to,
                                                                         Long orgId, String keyword) {
        LambdaQueryWrapper<AssetTransaction> wrapper = new LambdaQueryWrapper<>();
        if (assetId != null) wrapper.eq(AssetTransaction::getAssetId, assetId);
        if (from != null) wrapper.ge(AssetTransaction::getApplyDate, from);
        if (to != null) wrapper.le(AssetTransaction::getApplyDate, to);
        if (orgId != null) {
            Set<Long> assetIds = new HashSet<>();
            dataScope.visibleAssets().stream().filter(a -> orgId.equals(a.getOrgId())).forEach(a -> assetIds.add(a.getId()));
            if (assetIds.isEmpty()) wrapper.eq(AssetTransaction::getId, -1L);
            else wrapper.in(AssetTransaction::getAssetId, assetIds);
        }
        dataScope.applyTransactionWrapper(wrapper);
        if (keyword != null && !keyword.isBlank()) {
            Set<Long> kwAssetIds = new HashSet<>();
            dataScope.visibleAssets().stream()
                    .filter(a -> (a.getAssetNo() != null && a.getAssetNo().contains(keyword))
                            || (a.getName() != null && a.getName().contains(keyword)))
                    .forEach(a -> kwAssetIds.add(a.getId()));
            wrapper.and(w -> {
                boolean hasAsset = !kwAssetIds.isEmpty();
                if (hasAsset) w.in(AssetTransaction::getAssetId, kwAssetIds).or();
                w.like(AssetTransaction::getTransactionType, keyword)
                        .or().like(AssetTransaction::getHandler, keyword)
                        .or().like(AssetTransaction::getToUser, keyword)
                        .or().like(AssetTransaction::getFromUser, keyword)
                        .or().like(AssetTransaction::getToDept, keyword)
                        .or().like(AssetTransaction::getFromDept, keyword)
                        .or().like(AssetTransaction::getRemark, keyword);
            });
        }
        wrapper.orderByDesc(AssetTransaction::getId);
        return wrapper;
    }

    private void fillAssetInfo(List<AssetTransaction> rows) {
        Set<Long> assetIds = new HashSet<>();
        for (AssetTransaction tx : rows) if (tx.getAssetId() != null) assetIds.add(tx.getAssetId());
        if (assetIds.isEmpty()) return;
        java.util.Map<Long, Asset> assetMap = assetMapper.selectBatchIds(assetIds).stream()
                .collect(java.util.stream.Collectors.toMap(Asset::getId, a -> a, (a, b) -> a));
        for (AssetTransaction tx : rows) {
            Asset asset = assetMap.get(tx.getAssetId());
            if (asset != null) {
                tx.setAssetNo(asset.getAssetNo());
                tx.setAssetName(asset.getName());
            }
        }
    }

    @DeleteMapping("/transactions")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> clearTransactions() {
        operationService.voidAllTransactions();
        return Result.ok();
    }

    @GetMapping("/repairs")
    public Result<List<AssetRepair>> repairs(@RequestParam(required = false) Long assetId) {
        return Result.ok(operationService.repairs(assetId));
    }

    @PostMapping("/repairs")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_repair_list')")
    public Result<Long> saveRepair(@RequestBody AssetRepair repair) {
        return Result.ok(operationService.saveRepair(repair));
    }

    @PostMapping("/repairs/start")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_repair_list')")
    public Result<Long> startRepair(@RequestBody Requests.RepairStartRequest request) {
        return Result.ok(operationService.startRepair(request));
    }

    @PostMapping("/repairs/finish")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_repair_list')")
    public Result<Void> finishRepair(@RequestBody Requests.RepairFinishRequest request) {
        operationService.finishRepair(request);
        return Result.ok();
    }

    @DeleteMapping("/repairs/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_repair_list')")
    public Result<Void> deleteRepair(@PathVariable Long id) {
        operationService.deleteRepair(id);
        return Result.ok();
    }

    @GetMapping("/scrap")
    public Result<List<ScrapApplication>> scrap(@RequestParam(required = false) String status) {
        return Result.ok(operationService.scrapApplications(status));
    }

    @PostMapping("/scrap")
    @PreAuthorize("hasRole('ADMIN') or hasAnyAuthority('PERM_asset_scrap','PERM_scrap_list')")
    public Result<Long> applyScrap(@RequestBody Requests.ScrapRequest request) {
        return Result.ok(operationService.applyScrap(request));
    }

    @PostMapping("/scrap/review")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_scrap_list')")
    public Result<Void> reviewScrap(@RequestBody Requests.ScrapReviewRequest request) {
        operationService.reviewScrap(request);
        return Result.ok();
    }

    @DeleteMapping("/scrap/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAnyAuthority('PERM_asset_scrap','PERM_scrap_list')")
    public Result<Void> cancelScrap(@PathVariable Long id) {
        operationService.cancelScrap(id);
        return Result.ok();
    }

    @GetMapping("/scrap/warehouse")
    public Result<List<Asset>> scrapWarehouse(@RequestParam(required = false) String status) {
        return Result.ok(operationService.scrapWarehouse(status));
    }

    @PostMapping("/scrap/dispose")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_scrap_list')")
    public Result<Void> disposeScrap(@RequestBody Requests.DisposeRequest request) {
        operationService.disposeScrap(request);
        return Result.ok();
    }

    @GetMapping("/exchange")
    public Result<List<ToolExchange>> exchange(@RequestParam(required = false) String status) {
        return Result.ok(operationService.exchanges(status));
    }

    @PostMapping("/exchange")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_tool_exchange')")
    public Result<Long> applyExchange(@RequestBody Requests.ExchangeRequest request) {
        return Result.ok(operationService.applyExchange(request));
    }

    @PostMapping("/exchange/review")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_tool_exchange')")
    public Result<Void> reviewExchange(@RequestBody Requests.ExchangeReviewRequest request) {
        operationService.reviewExchange(request);
        return Result.ok();
    }
}
