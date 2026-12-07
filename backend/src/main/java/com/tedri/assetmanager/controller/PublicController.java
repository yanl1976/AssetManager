package com.tedri.assetmanager.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tedri.assetmanager.common.Result;
import com.tedri.assetmanager.entity.Asset;
import com.tedri.assetmanager.mapper.AssetMapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 免登录公开接口：仅提供资产检索，不返回任何人员信息。 */
@RestController
@RequestMapping("/api/v1/public")
public class PublicController {
    private final AssetMapper assetMapper;

    public PublicController(AssetMapper assetMapper) {
        this.assetMapper = assetMapper;
    }

    @GetMapping("/search")
    public Result<Map<String, Object>> search(@RequestParam(required = false) String keyword) {
        String kw = keyword == null ? "" : keyword.trim();
        LambdaQueryWrapper<Asset> assetWrapper = new LambdaQueryWrapper<>();
        if (!kw.isEmpty()) {
            assetWrapper.and(w -> w.like(Asset::getAssetNo, kw).or().like(Asset::getName, kw));
        }
        assetWrapper.eq(Asset::getDeleted, 0).last("LIMIT 50");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("assets", assetMapper.selectList(assetWrapper));
        return Result.ok(data);
    }

    @GetMapping("/asset")
    public Result<Asset> asset(@RequestParam String assetNo) {
        return Result.ok(assetMapper.selectOne(new LambdaQueryWrapper<Asset>()
                .eq(Asset::getAssetNo, assetNo)
                .eq(Asset::getDeleted, 0)
                .last("LIMIT 1")));
    }
}
