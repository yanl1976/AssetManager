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
import java.util.List;

@RestController
@RequestMapping("/api/v1/operations")
public class OperationController {
    private final AssetService assetService;
    private final OperationService operationService;
    private final AssetTransactionMapper transactionMapper;

    public OperationController(AssetService assetService, OperationService operationService,
                               AssetTransactionMapper transactionMapper) {
        this.assetService = assetService;
        this.operationService = operationService;
        this.transactionMapper = transactionMapper;
    }

    @PostMapping("/borrow")
    @PreAuthorize("hasAnyRole('ADMIN','DEVICE_MANAGER')")
    public Result<Void> borrow(@RequestBody Requests.AssetMoveRequest request) {
        assetService.borrow(request);
        return Result.ok();
    }

    @PostMapping("/return")
    @PreAuthorize("hasAnyRole('ADMIN','DEVICE_MANAGER')")
    public Result<Void> returnAsset(@RequestBody Requests.ReturnRequest request) {
        assetService.returnAsset(request);
        return Result.ok();
    }

    @PostMapping("/transfer")
    @PreAuthorize("hasAnyRole('ADMIN','DEVICE_MANAGER')")
    public Result<Void> transfer(@RequestBody Requests.AssetMoveRequest request) {
        assetService.transfer(request);
        return Result.ok();
    }

    @GetMapping("/approvals")
    public Result<List<Requests.ApprovalItem>> approvals() {
        return Result.ok(operationService.pendingApprovals());
    }

    @PostMapping("/approvals/review")
    @PreAuthorize("hasAnyRole('ADMIN','DEVICE_MANAGER')")
    public Result<Void> reviewApproval(@RequestBody Requests.ApprovalReviewRequest request) {
        operationService.reviewApproval(request);
        return Result.ok();
    }

    @GetMapping("/transactions")
    public Result<List<AssetTransaction>> transactions(
            @RequestParam(required = false) Long assetId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LambdaQueryWrapper<AssetTransaction> wrapper = new LambdaQueryWrapper<>();
        if (assetId != null) wrapper.eq(AssetTransaction::getAssetId, assetId);
        if (from != null) wrapper.ge(AssetTransaction::getApplyDate, from);
        if (to != null) wrapper.le(AssetTransaction::getApplyDate, to);
        wrapper.orderByDesc(AssetTransaction::getId);
        return Result.ok(transactionMapper.selectList(wrapper));
    }

    @GetMapping("/repairs")
    public Result<List<AssetRepair>> repairs(@RequestParam(required = false) Long assetId) {
        return Result.ok(operationService.repairs(assetId));
    }

    @PostMapping("/repairs")
    @PreAuthorize("hasAnyRole('ADMIN','DEVICE_MANAGER')")
    public Result<Long> saveRepair(@RequestBody AssetRepair repair) {
        return Result.ok(operationService.saveRepair(repair));
    }

    @PostMapping("/repairs/start")
    @PreAuthorize("hasAnyRole('ADMIN','DEVICE_MANAGER')")
    public Result<Long> startRepair(@RequestBody Requests.RepairStartRequest request) {
        return Result.ok(operationService.startRepair(request));
    }

    @PostMapping("/repairs/finish")
    @PreAuthorize("hasAnyRole('ADMIN','DEVICE_MANAGER')")
    public Result<Void> finishRepair(@RequestBody Requests.RepairFinishRequest request) {
        operationService.finishRepair(request);
        return Result.ok();
    }

    @DeleteMapping("/repairs/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','DEVICE_MANAGER')")
    public Result<Void> deleteRepair(@PathVariable Long id) {
        operationService.deleteRepair(id);
        return Result.ok();
    }

    @GetMapping("/scrap")
    public Result<List<ScrapApplication>> scrap(@RequestParam(required = false) String status) {
        return Result.ok(operationService.scrapApplications(status));
    }

    @PostMapping("/scrap")
    @PreAuthorize("hasAnyRole('ADMIN','DEVICE_MANAGER')")
    public Result<Long> applyScrap(@RequestBody Requests.ScrapRequest request) {
        return Result.ok(operationService.applyScrap(request));
    }

    @PostMapping("/scrap/review")
    @PreAuthorize("hasAnyRole('ADMIN','DEVICE_MANAGER')")
    public Result<Void> reviewScrap(@RequestBody Requests.ScrapReviewRequest request) {
        operationService.reviewScrap(request);
        return Result.ok();
    }

    @GetMapping("/scrap/warehouse")
    public Result<List<Asset>> scrapWarehouse(@RequestParam(required = false) String status) {
        return Result.ok(operationService.scrapWarehouse(status));
    }

    @PostMapping("/scrap/dispose")
    @PreAuthorize("hasAnyRole('ADMIN','DEVICE_MANAGER')")
    public Result<Void> disposeScrap(@RequestBody Requests.DisposeRequest request) {
        operationService.disposeScrap(request);
        return Result.ok();
    }

    @GetMapping("/exchange")
    public Result<List<ToolExchange>> exchange(@RequestParam(required = false) String status) {
        return Result.ok(operationService.exchanges(status));
    }

    @PostMapping("/exchange")
    @PreAuthorize("hasAnyRole('ADMIN','DEVICE_MANAGER')")
    public Result<Long> applyExchange(@RequestBody Requests.ExchangeRequest request) {
        return Result.ok(operationService.applyExchange(request));
    }

    @PostMapping("/exchange/review")
    @PreAuthorize("hasAnyRole('ADMIN','DEVICE_MANAGER')")
    public Result<Void> reviewExchange(@RequestBody Requests.ExchangeReviewRequest request) {
        operationService.reviewExchange(request);
        return Result.ok();
    }
}
