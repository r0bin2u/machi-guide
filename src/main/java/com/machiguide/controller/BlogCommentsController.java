package com.machiguide.controller;


import com.machiguide.dto.Result;
import com.machiguide.entity.BlogComments;
import com.machiguide.service.IBlogCommentsService;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;

@RestController
@RequestMapping("/blog-comments")
public class BlogCommentsController {

    @Resource
    private IBlogCommentsService blogCommentsService;

    @PostMapping
    public Result addBlogComment(@RequestBody BlogComments comment) {
        return blogCommentsService.addBlogComment(comment);
    }

    /**
     * Fetch top-level comments for a blog post (paginated)
     * GET /blog-comments/of/blog/{blogId}?current=1
     */
    @GetMapping("/of/blog/{blogId}")
    public Result queryByBlog(@PathVariable("blogId") Long blogId,
                              @RequestParam(value = "current", defaultValue = "1") Integer current) {
        return blogCommentsService.queryCommentsByBlogId(blogId, current);
    }

     /**
     * Fetch replies to a top-level comment (paginated)
     * GET /blog-comments/of/comment/{parentId}?current=1
     */
     @GetMapping("/of/comment/{parentId}")
    public Result queryReplies(@PathVariable("parentId") Long parentId,
                               @RequestParam(value = "current", defaultValue = "1") Integer current) {
         return blogCommentsService.queryCommentReplies(parentId, current);

     }
}
