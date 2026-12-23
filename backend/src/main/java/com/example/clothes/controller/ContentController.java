package com.example.clothes.controller;

import com.example.clothes.common.Result;
import com.example.clothes.domain.ForumComment;
import com.example.clothes.domain.ForumPost;
import com.example.clothes.domain.NewsArticle;
import com.example.clothes.domain.NewsCategory;
import com.example.clothes.service.ContentService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** 环保资讯与旧物改造论坛 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ContentController {

    private final ContentService contentService;

    @GetMapping("/news/categories")
    public Result<List<NewsCategory>> newsCategories() {
        return Result.ok(contentService.listNewsCategories());
    }

    @GetMapping("/news")
    public Result<List<NewsArticle>> news(@RequestParam(required = false) Long categoryId,
                                          @RequestParam(required = false) String status) {
        return Result.ok(contentService.listNews(categoryId, status));
    }

    @PostMapping("/news")
    public Result<NewsArticle> createNews(@RequestBody ContentService.NewsCreateReq req) {
        return Result.ok(contentService.createNews(req));
    }

    @PutMapping("/news/{id}/status")
    public Result<Void> newsStatus(@PathVariable Long id, @RequestParam String status) {
        contentService.updateNewsStatus(id, status);
        return Result.ok();
    }

    @GetMapping("/forum/posts")
    public Result<List<ForumPost>> posts(@RequestParam(required = false) String status) {
        return Result.ok(contentService.listPosts(status));
    }

    @PostMapping("/forum/posts")
    public Result<ForumPost> createPost(@RequestBody ContentService.PostCreateReq req) {
        return Result.ok(contentService.createPost(req));
    }

    @GetMapping("/forum/posts/{id}/comments")
    public Result<List<ForumComment>> comments(@PathVariable Long id) {
        return Result.ok(contentService.listComments(id));
    }

    @PostMapping("/forum/comments")
    public Result<ForumComment> addComment(@RequestBody ContentService.CommentCreateReq req) {
        return Result.ok(contentService.addComment(req));
    }

    @PostMapping("/forum/posts/{id}/like")
    public Result<Map<String, Object>> toggleLike(@PathVariable Long id) {
        return Result.ok(contentService.toggleLike(id));
    }

    @PutMapping("/forum/posts/{id}/status")
    public Result<Void> updatePost(@PathVariable Long id,
                                   @RequestParam(required = false) String status,
                                   @RequestParam(required = false) Integer topFlag) {
        contentService.updatePostStatus(id, status, topFlag);
        return Result.ok();
    }
}
