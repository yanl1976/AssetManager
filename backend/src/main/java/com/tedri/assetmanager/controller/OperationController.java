package com.tedri.assetmanager.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tedri.assetmanager.common.Result;
import com.tedri.assetmanager.dto.Requests;
import com.tedri.assetmanager.entity.Asset;
import com.tedri.assetmanager.entity.AssetRepair;
import com.tedri.assetmanager.entity.AssetTransaction;
import com.tedri.assetmanager.entity.ScrapApplication;
import com.tedri.assetmanager.entity.ToolExchange;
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
    private final DataScopeService dataScope;

    public OperationController(AssetService assetService, OperationService operationService,
                               AssetTransactionMapper transactionMapper, DataScopeService dataScope) {
        this.assetService = assetService;
        this.operationService = operationService;
        this.transactionMapper = transactionMapper;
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

    @PostMapping("/approvals/review")
    @PreAuthorize("hasRole('ADMIN') or hasAnyAuthority('PERM_asset_borrow','PERM_asset_return','PERM_asset_scrap','PERM_tool_exchange')")
    public Result<Void> reviewApproval(@RequestBody Requests.ApprovalReviewRequest request) {
        operationService.reviewApproval(request);
        return Result.ok();
    }

    @GetMapping("/transactions")
    public Result<List<AssetTransaction>> transactions(
            @RequestParam(required = false) Long assetId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long orgId) {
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
        wrapper.orderByDesc(AssetTransaction::getId);
        return Result.ok(transactionMapper.selectList(wrapper));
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
