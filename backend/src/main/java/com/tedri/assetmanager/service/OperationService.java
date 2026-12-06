package com.tedri.assetmanager.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tedri.assetmanager.common.BusinessException;
import com.tedri.assetmanager.common.ErrorCode;
import com.tedri.assetmanager.dto.Requests;
import com.tedri.assetmanager.entity.AssetRepair;
import com.tedri.assetmanager.entity.ScrapApplication;
import com.tedri.assetmanager.entity.ToolExchange;
import com.tedri.assetmanager.mapper.AssetRepairMapper;
import com.tedri.assetmanager.mapper.ScrapApplicationMapper;
import com.tedri.assetmanager.mapper.ToolExchangeMapper;
import com.tedri.assetmanager.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
public class OperationService {
    private final AssetRepairMapper repairMapper;
    private final ScrapApplicationMapper scrapMapper;
    private final ToolExchangeMapper exchangeMapper;
    private final AssetService assetService;

    public OperationService(AssetRepairMapper repairMapper, ScrapApplicationMapper scrapMapper,
                            ToolExchangeMapper exchangeMapper, AssetService assetService) {
        this.repairMapper = repairMapper;
        this.scrapMapper = scrapMapper;
        this.exchangeMapper = exchangeMapper;
        this.assetService = assetService;
    }

    public List<AssetRepair> repairs(Long assetId) {
        LambdaQueryWrapper<AssetRepair> wrapper = new LambdaQueryWrapper<>();
        if (assetId != null) wrapper.eq(AssetRepair::getAssetId, assetId);
        wrapper.orderByDesc(AssetRepair::getRepairDate, AssetRepair::getId);
        return repairMapper.selectList(wrapper);
    }

    public Long saveRepair(AssetRepair repair) {
        assetService.require(repair.getAssetId());
        if (repair.getId() == null) {
            repairMapper.insert(repair);
        } else {
            repairMapper.updateById(repair);
        }
        return repair.getId();
    }

    public void deleteRepair(Long id) {
        repairMapper.deleteById(id);
    }

    public List<ScrapApplication> scrapApplications(String status) {
        LambdaQueryWrapper<ScrapApplication> wrapper = new LambdaQueryWrapper<>();
        if (status != null && !status.isBlank()) wrapper.eq(ScrapApplication::getStatus, status);
        wrapper.orderByDesc(ScrapApplication::getId);
        return scrapMapper.selectList(wrapper);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long applyScrap(Requests.ScrapRequest request) {
        assetService.require(request.getAssetId());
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
        wrapper.orderByDesc(ToolExchange::getId);
        return exchangeMapper.selectList(wrapper);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long applyExchange(Requests.ExchangeRequest request) {
        if (request.getOldAssetId() != null) assetService.require(request.getOldAssetId());
        if (request.getNewAssetId() != null) assetService.require(request.getNewAssetId());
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

    private static String operator() {
        var user = SecurityUtils.currentUser();
        return user == null ? "system" : (user.getName() == null ? user.getUsername() : user.getName());
    }
}
