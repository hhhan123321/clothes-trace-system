package com.example.clothes.controller;

import com.example.clothes.common.Result;
import com.example.clothes.domain.ItemTag;
import com.example.clothes.domain.UserItem;
import com.example.clothes.service.ItemService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** 旧物信息管理与标签字典 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ItemController {

    private final ItemService itemService;

    @GetMapping("/tags")
    public Result<List<ItemTag>> tags() {
        return Result.ok(itemService.listTags());
    }

    @GetMapping("/items")
    public Result<List<UserItem>> list(@RequestParam(required = false) Long userId,
                                       @RequestParam(required = false) String status) {
        return Result.ok(itemService.listItems(userId, status));
    }

    @PostMapping("/items")
    public Result<UserItem> create(@RequestBody ItemService.ItemCreateReq req) {
        return Result.ok(itemService.createItem(req));
    }

    @GetMapping("/items/{id}")
    public Result<Map<String, Object>> detail(@PathVariable Long id) {
        return Result.ok(itemService.itemDetail(id));
    }

    @PutMapping("/items/status")
    public Result<Void> updateStatus(@RequestBody ItemService.ItemStatusReq req) {
        itemService.updateStatus(req);
        return Result.ok();
    }
}
