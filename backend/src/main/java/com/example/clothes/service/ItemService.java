package com.example.clothes.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.clothes.common.BizException;
import com.example.clothes.domain.*;
import com.example.clothes.mapper.*;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** 旧物信息档案服务：分类图片详情上传 + 手选标签 */
@Service
@RequiredArgsConstructor
public class ItemService {

    private final UserItemMapper itemMapper;
    private final UserItemPhotoMapper photoMapper;
    private final UserItemTagMapper itemTagMapper;
    private final ItemTagMapper tagMapper;
    private final BatchService batchService;

    @Data
    public static class ItemCreateReq {
        private String title;
        private Long categoryId;
        private String description;
        private String coverUrl;
        private String gradeCode;
        private String material;
        private BigDecimal estimatedWeightKg;
        private List<String> photoUrls;
        private List<Long> tagIds;
    }

    @Data
    public static class ItemStatusReq {
        private Long itemId;
        private String status;
    }

    public List<ItemTag> listTags() {
        return tagMapper.selectList(new LambdaQueryWrapper<ItemTag>()
                .eq(ItemTag::getStatus, 1).orderByAsc(ItemTag::getTagType, ItemTag::getSortOrder));
    }

    @Transactional(rollbackFor = Exception.class)
    public UserItem createItem(ItemCreateReq req) {
        if (req.getTitle() == null || req.getTitle().isBlank()) throw new BizException("旧物名称不能为空");
        Long userId = batchService.currentOperatorId();
        if (userId == null) throw new BizException("请先登录");

        UserItem item = new UserItem();
        item.setUserId(userId);
        item.setCategoryId(req.getCategoryId());
        item.setTitle(req.getTitle().trim());
        item.setDescription(req.getDescription());
        item.setCoverUrl(req.getCoverUrl());
        item.setGradeCode(req.getGradeCode());
        item.setMaterial(req.getMaterial());
        item.setEstimatedWeightKg(req.getEstimatedWeightKg());
        item.setStatus("AVAILABLE");
        item.setDeleted(0);
        itemMapper.insert(item);

        if (req.getPhotoUrls() != null) {
            int order = 0;
            for (String url : req.getPhotoUrls()) {
                if (url == null || url.isBlank()) continue;
                UserItemPhoto p = new UserItemPhoto();
                p.setItemId(item.getId());
                p.setPhotoUrl(url.trim());
                p.setSortOrder(order++);
                photoMapper.insert(p);
            }
        }
        if (req.getTagIds() != null) {
            for (Long tagId : req.getTagIds()) {
                if (tagMapper.selectById(tagId) == null) throw new BizException("标签不存在：" + tagId);
                itemTagMapper.bind(item.getId(), tagId);
            }
        }
        return item;
    }

    public List<UserItem> listItems(Long userId, String status) {
        return itemMapper.selectList(new LambdaQueryWrapper<UserItem>()
                .eq(userId != null, UserItem::getUserId, userId)
                .eq(status != null && !status.isBlank(), UserItem::getStatus, status)
                .orderByDesc(UserItem::getCreatedAt));
    }

    public Map<String, Object> itemDetail(Long id) {
        UserItem item = itemMapper.selectById(id);
        if (item == null) throw new BizException("旧物档案不存在");
        List<UserItemPhoto> photos = photoMapper.selectList(new LambdaQueryWrapper<UserItemPhoto>()
                .eq(UserItemPhoto::getItemId, id).orderByAsc(UserItemPhoto::getSortOrder));
        List<Long> tagIds = itemTagMapper.selectTagIds(id);
        return Map.of("item", item, "photos", photos, "tagIds", tagIds);
    }

    public void updateStatus(ItemStatusReq req) {
        UserItem item = itemMapper.selectById(req.getItemId());
        if (item == null) throw new BizException("旧物档案不存在");
        if (req.getStatus() == null || !List.of("AVAILABLE", "RESERVED", "RECYCLED", "OFFLINE")
                .contains(req.getStatus())) throw new BizException("旧物状态不合法");
        item.setStatus(req.getStatus());
        itemMapper.updateById(item);
    }
}
