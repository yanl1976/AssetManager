package com.tedri.assetmanager.controller;

import com.tedri.assetmanager.common.Result;
import com.tedri.assetmanager.dto.Requests;
import com.tedri.assetmanager.entity.StockItem;
import com.tedri.assetmanager.entity.StockRecord;
import com.tedri.assetmanager.mapper.StockItemMapper;
import com.tedri.assetmanager.service.StockService;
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

import java.util.List;

@RestController
@RequestMapping("/api/v1/stock")
public class StockController {
    private final StockService stockService;
    private final StockItemMapper itemMapper;

    public StockController(StockService stockService, StockItemMapper itemMapper) {
        this.stockService = stockService;
        this.itemMapper = itemMapper;
    }

    @GetMapping("/items")
    public Result<List<StockItem>> items(@RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) Long categoryId,
                                         @RequestParam(required = false) Long orgId) {
        return Result.ok(stockService.items(keyword, categoryId, orgId));
    }

    @GetMapping("/warnings")
    public Result<List<StockItem>> warnings() {
        return Result.ok(stockService.warnings());
    }

    @GetMapping("/items/{id}")
    public Result<StockItem> item(@PathVariable Long id) {
        return Result.ok(stockService.requireScopedItem(id));
    }

    @PostMapping("/items")
    @PreAuthorize("hasRole('ADMIN') or hasAnyAuthority('PERM_stock_in','PERM_stock_out')")
    public Result<Long> createItem(@RequestBody StockItem item) {
        stockService.requireScopedItemForCreate(item);
        item.setId(null);
        itemMapper.insert(item);
        return Result.ok(item.getId());
    }

    @PutMapping("/items/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAnyAuthority('PERM_stock_in','PERM_stock_out')")
    public Result<Void> updateItem(@PathVariable Long id, @RequestBody StockItem item) {
        stockService.requireScopedItem(id);
        item.setId(id);
        itemMapper.updateById(item);
        return Result.ok();
    }

    @DeleteMapping("/items/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAnyAuthority('PERM_stock_in','PERM_stock_out')")
    public Result<Void> deleteItem(@PathVariable Long id) {
        stockService.requireScopedItem(id);
        itemMapper.deleteById(id);
        return Result.ok();
    }

    @PostMapping("/move")
    @PreAuthorize("hasRole('ADMIN') or hasAnyAuthority('PERM_stock_in','PERM_stock_out')")
    public Result<Long> move(@RequestBody Requests.StockMoveRequest request) {
        return Result.ok(stockService.move(request));
    }

    @GetMapping("/records")
    public Result<List<StockRecord>> records(@RequestParam(required = false) Long itemId) {
        return Result.ok(stockService.records(itemId));
    }
}
