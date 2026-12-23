package com.example.clothes.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.clothes.common.BizException;
import com.example.clothes.domain.*;
import com.example.clothes.mapper.*;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** 环保资讯与旧物改造论坛服务 */
@Service
@RequiredArgsConstructor
public class ContentService {

    private final NewsCategoryMapper newsCategoryMapper;
    private final NewsArticleMapper newsArticleMapper;
    private final ForumPostMapper forumPostMapper;
    private final ForumCommentMapper forumCommentMapper;
    private final ForumPostLikeMapper forumPostLikeMapper;
    private final BatchService batchService;

    @Data
    public static class NewsCreateReq {
        private String title;
        private Long categoryId;
        private String coverUrl;
        private String summary;
        private String content;
        private String status;
    }

    @Data
    public static class PostCreateReq {
        private String title;
        private String content;
        private String coverUrl;
        private String topic;
    }

    @Data
    public static class CommentCreateReq {
        private Long postId;
        private Long parentId;
        private String content;
    }

    public List<NewsCategory> listNewsCategories() {
        return newsCategoryMapper.selectList(new LambdaQueryWrapper<NewsCategory>()
                .eq(NewsCategory::getStatus, 1).orderByAsc(NewsCategory::getSortOrder));
    }

    public List<NewsArticle> listNews(Long categoryId, String status) {
        return newsArticleMapper.selectList(new LambdaQueryWrapper<NewsArticle>()
                .eq(categoryId != null, NewsArticle::getCategoryId, categoryId)
                .eq(status != null && !status.isBlank(), NewsArticle::getStatus, status)
                .orderByDesc(NewsArticle::getPublishedAt, NewsArticle::getCreatedAt));
    }

    @Transactional(rollbackFor = Exception.class)
    public NewsArticle createNews(NewsCreateReq req) {
        if (req.getTitle() == null || req.getTitle().isBlank()
                || req.getContent() == null || req.getContent().isBlank()) {
            throw new BizException("资讯标题与正文不能为空");
        }
        String status = req.getStatus() == null ? "PUBLISHED" : req.getStatus();
        if (!List.of("DRAFT", "PUBLISHED", "OFFLINE").contains(status)) {
            throw new BizException("资讯状态不合法");
        }
        NewsArticle a = new NewsArticle();
        a.setTitle(req.getTitle().trim());
        a.setCategoryId(req.getCategoryId());
        a.setCoverUrl(req.getCoverUrl());
        a.setSummary(req.getSummary());
        a.setContent(req.getContent());
        a.setAuthorUserId(batchService.currentOperatorId());
        a.setStatus(status);
        a.setPublishedAt("PUBLISHED".equals(status) ? LocalDateTime.now() : null);
        a.setDeleted(0);
        newsArticleMapper.insert(a);
        return a;
    }

    public void updateNewsStatus(Long id, String status) {
        NewsArticle a = newsArticleMapper.selectById(id);
        if (a == null) throw new BizException("资讯不存在");
        if (!List.of("DRAFT", "PUBLISHED", "OFFLINE").contains(status)) {
            throw new BizException("资讯状态不合法");
        }
        a.setStatus(status);
        if ("PUBLISHED".equals(status) && a.getPublishedAt() == null) a.setPublishedAt(LocalDateTime.now());
        newsArticleMapper.updateById(a);
    }

    public List<ForumPost> listPosts(String status) {
        return forumPostMapper.selectList(new LambdaQueryWrapper<ForumPost>()
                .eq(status != null && !status.isBlank(), ForumPost::getStatus, status)
                .orderByDesc(ForumPost::getTopFlag, ForumPost::getCreatedAt));
    }

    @Transactional(rollbackFor = Exception.class)
    public ForumPost createPost(PostCreateReq req) {
        if (req.getTitle() == null || req.getTitle().isBlank()
                || req.getContent() == null || req.getContent().isBlank()) {
            throw new BizException("帖子标题与正文不能为空");
        }
        ForumPost p = new ForumPost();
        p.setTitle(req.getTitle().trim());
        p.setContent(req.getContent());
        p.setCoverUrl(req.getCoverUrl());
        p.setTopic(req.getTopic());
        p.setUserId(batchService.currentOperatorId());
        p.setStatus("PUBLISHED");
        p.setTopFlag(0);
        p.setDeleted(0);
        forumPostMapper.insert(p);
        return p;
    }

    public List<ForumComment> listComments(Long postId) {
        return forumCommentMapper.selectList(new LambdaQueryWrapper<ForumComment>()
                .eq(ForumComment::getPostId, postId)
                .eq(ForumComment::getDeleted, 0)
                .orderByAsc(ForumComment::getCreatedAt));
    }

    @Transactional(rollbackFor = Exception.class)
    public ForumComment addComment(CommentCreateReq req) {
        if (req.getPostId() == null || req.getContent() == null || req.getContent().isBlank()) {
            throw new BizException("帖子与评论内容不能为空");
        }
        if (forumPostMapper.selectById(req.getPostId()) == null) throw new BizException("帖子不存在");
        ForumComment c = new ForumComment();
        c.setPostId(req.getPostId());
        c.setParentId(req.getParentId());
        c.setUserId(batchService.currentOperatorId());
        c.setContent(req.getContent().trim());
        c.setStatus(1);
        c.setDeleted(0);
        forumCommentMapper.insert(c);
        return c;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> toggleLike(Long postId) {
        if (forumPostMapper.selectById(postId) == null) throw new BizException("帖子不存在");
        Long userId = batchService.currentOperatorId();
        int deleted = forumPostLikeMapper.unbind(postId, userId);
        boolean liked = deleted == 0;
        if (liked) forumPostLikeMapper.bind(postId, userId);
        return Map.of("liked", liked, "likeCount", forumPostLikeMapper.countByPost(postId));
    }

    @Transactional(rollbackFor = Exception.class)
    public void updatePostStatus(Long postId, String status, Integer topFlag) {
        ForumPost p = forumPostMapper.selectById(postId);
        if (p == null) throw new BizException("帖子不存在");
        if (status != null) {
            if (!List.of("PENDING", "PUBLISHED", "OFFLINE").contains(status)) {
                throw new BizException("帖子状态不合法");
            }
            p.setStatus(status);
        }
        if (topFlag != null) p.setTopFlag(topFlag);
        forumPostMapper.updateById(p);
    }
}
