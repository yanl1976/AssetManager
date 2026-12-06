package com.tedri.assetmanager.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tedri.assetmanager.common.Result;
import com.tedri.assetmanager.entity.Asset;
import com.tedri.assetmanager.entity.Person;
import com.tedri.assetmanager.mapper.AssetMapper;
import com.tedri.assetmanager.mapper.PersonMapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/public")
public class PublicController {
    private final AssetMapper assetMapper;
    private final PersonMapper personMapper;

    public PublicController(AssetMapper assetMapper, PersonMapper personMapper) {
        this.assetMapper = assetMapper;
        this.personMapper = personMapper;
    }

    @GetMapping("/search")
    public Result<Map<String, Object>> search(@RequestParam(required = false) String keyword) {
        String kw = keyword == null ? "" : keyword.trim();
        LambdaQueryWrapper<Person> personWrapper = new LambdaQueryWrapper<>();
        LambdaQueryWrapper<Asset> assetWrapper = new LambdaQueryWrapper<>();
        if (!kw.isEmpty()) {
            personWrapper.and(w -> w.like(Person::getName, kw).or().like(Person::getJobNumber, kw));
            assetWrapper.and(w -> w.like(Asset::getAssetNo, kw).or().like(Asset::getName, kw));
        }
        personWrapper.eq(Person::getDeleted, 0).last("LIMIT 50");
        assetWrapper.eq(Asset::getDeleted, 0).last("LIMIT 50");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("persons", personMapper.selectList(personWrapper));
        data.put("assets", assetMapper.selectList(assetWrapper));
        return Result.ok(data);
    }

    @GetMapping("/person-assets")
    public Result<List<Asset>> personAssets(@RequestParam String personName) {
        return Result.ok(assetMapper.selectList(new LambdaQueryWrapper<Asset>()
                .eq(Asset::getDeleted, 0)
                .like(Asset::getKeeper, personName)
                .orderByDesc(Asset::getId)));
    }

    @GetMapping("/asset")
    public Result<Asset> asset(@RequestParam String assetNo) {
        return Result.ok(assetMapper.selectOne(new LambdaQueryWrapper<Asset>()
                .eq(Asset::getAssetNo, assetNo)
                .eq(Asset::getDeleted, 0)
                .last("LIMIT 1")));
    }
}
