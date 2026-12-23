package com.example.clothes.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.clothes.common.Result;
import com.example.clothes.domain.*;
import com.example.clothes.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 基础主体与字典查询/维护接口 */
@RestController
@RequestMapping("/api/master")
@RequiredArgsConstructor
public class MasterDataController {

    private final CollectionPointMapper pointMapper;
    private final RecipientOrgMapper orgMapper;
    private final DonorMapper donorMapper;
    private final ClothCategoryMapper categoryMapper;
    private final DictItemMapper dictMapper;
    private final ThankLetterMapper thankLetterMapper;

    @GetMapping("/points")
    public Result<List<CollectionPoint>> points() {
        return Result.ok(pointMapper.selectList(new LambdaQueryWrapper<CollectionPoint>().orderByAsc(CollectionPoint::getId)));
    }

    @PostMapping("/points")
    public Result<CollectionPoint> addPoint(@RequestBody CollectionPoint p) {
        pointMapper.insert(p);
        return Result.ok(p);
    }

    @GetMapping("/orgs")
    public Result<List<RecipientOrg>> orgs() {
        return Result.ok(orgMapper.selectList(new LambdaQueryWrapper<RecipientOrg>().orderByAsc(RecipientOrg::getId)));
    }

    @PostMapping("/orgs")
    public Result<RecipientOrg> addOrg(@RequestBody RecipientOrg o) {
        orgMapper.insert(o);
        return Result.ok(o);
    }

    @GetMapping("/donors")
    public Result<List<Donor>> donors() {
        return Result.ok(donorMapper.selectList(new LambdaQueryWrapper<Donor>().orderByDesc(Donor::getId)));
    }

    @GetMapping("/categories")
    public Result<List<ClothCategory>> categories() {
        return Result.ok(categoryMapper.selectList(new LambdaQueryWrapper<ClothCategory>().orderByAsc(ClothCategory::getSortOrder)));
    }

    @GetMapping("/dicts")
    public Result<List<DictItem>> dicts(@RequestParam(required = false) String type) {
        return Result.ok(dictMapper.selectList(new LambdaQueryWrapper<DictItem>()
                .eq(type != null && !type.isBlank(), DictItem::getDictType, type)
                .orderByAsc(DictItem::getSortOrder)));
    }

    @GetMapping("/thank-letters")
    public Result<List<ThankLetter>> thankLetters() {
        return Result.ok(thankLetterMapper.selectList(new LambdaQueryWrapper<ThankLetter>()
                .orderByDesc(ThankLetter::getIssuedAt)));
    }
}
