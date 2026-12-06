package com.tedri.assetmanager.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tedri.assetmanager.common.BusinessException;
import com.tedri.assetmanager.common.ErrorCode;
import com.tedri.assetmanager.dto.Requests;
import com.tedri.assetmanager.entity.StockItem;
import com.tedri.assetmanager.entity.StockRecord;
import com.tedri.assetmanager.mapper.StockItemMapper;
import com.tedri.assetmanager.mapper.StockRecordMapper;
import com.tedri.assetmanager.security.LoginUser;
import com.tedri.assetmanager.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
public class StockService {
    private final StockItemMapper itemMapper;
    private final StockRecordMapper recordMapper;

    public StockService(StockItemMapper itemMapper, StockRecordMapper recordMapper) {
        this.itemMapper = itemMapper;
        this.recordMapper = recordMapper;
    }

    public List<StockItem> items(String keyword, Long categoryId) {
        LambdaQueryWrapper<StockItem> wrapper = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w.like(StockItem::getItemNo, keyword).or().like(StockItem::getName, keyword));
        }
        if (categoryId != null) wrapper.eq(StockItem::getCategoryId, categoryId);
        LoginUser user = SecurityUtils.currentUser();
        if (user != null && !SecurityUtils.isAdmin() && !user.getStockCategoryIds().isEmpty()) {
            wrapper.in(StockItem::getCategoryId, user.getStockCategoryIds());
        }
        wrapper.orderByDesc(StockItem::getId);
        return itemMapper.selectList(wrapper);
    }

    public List<StockItem> warnings() {
        return itemMapper.selectList(new LambdaQueryWrapper<StockItem>()
                .apply("quantity <= min_stock")
                .orderByAsc(StockItem::getQuantity));
    }

    public List<StockRecord> records(Long itemId) {
        LambdaQueryWrapper<StockRecord> wrapper = new LambdaQueryWrapper<>();
        if (itemId != null) wrapper.eq(StockRecord::getItemId, itemId);
        wrapper.orderByDesc(StockRecord::getId);
        return recordMapper.selectList(wrapper);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long move(Requests.StockMoveRequest request) {
        StockItem item = itemMapper.selectById(request.getItemId());
        if (item == null) throw new BusinessException(ErrorCode.NOT_FOUND, "库存物资不存在");
        if (request.getQuantity() == null || request.getQuantity() <= 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "数量必须为正整数");
        }
        boolean outbound = isOutbound(request.getRecordType());
        int current = item.getQuantity() == null ? 0 : item.getQuantity();
        int next = outbound ? current - request.getQuantity() : current + request.getQuantity();
        if (next < 0) throw new BusinessException(ErrorCode.CONFLICT, "库存不足，当前数量：" + current);
        item.setQuantity(next);
        if (!outbound && request.getPrice() != null) item.setUnitPrice(request.getPrice());
        itemMapper.updateById(item);

        StockRecord record = new StockRecord();
        record.setItemId(item.getId());
        record.setRecordType(request.getRecordType());
        record.setQuantity(outbound ? -request.getQuantity() : request.getQuantity());
        record.setPrice(request.getPrice() == null ? item.getUnitPrice() : request.getPrice());
        record.setTotal(record.getPrice() == null ? BigDecimal.ZERO
                : record.getPrice().multiply(BigDecimal.valueOf(request.getQuantity())));
        record.setApplicant(request.getApplicant());
        record.setHandler(request.getHandler() == null ? operator() : request.getHandler());
        record.setHandleDate(request.getHandleDate() == null ? LocalDate.now() : request.getHandleDate());
        record.setRemark(request.getRemark());
        recordMapper.insert(record);
        return record.getId();
    }

    private static boolean isOutbound(String type) {
        return type.contains("出") || type.contains("领用") || type.contains("借用") || type.contains("报废");
    }

    private static String operator() {
        var user = SecurityUtils.currentUser();
        return user == null ? "system" : (user.getName() == null ? user.getUsername() : user.getName());
    }
}
