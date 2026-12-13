package com.machiguide.service;

import com.machiguide.dto.Result;
import com.machiguide.entity.BlogComments;
import com.baomidou.mybatisplus.extension.service.IService;

public interface IBlogCommentsService extends IService<BlogComments> {

    Result addBlogComment(BlogComments comment);

    Result queryCommentsByBlogId(Long blogId, Integer current);

    Result queryCommentReplies(Long parentId, Integer current);
}
