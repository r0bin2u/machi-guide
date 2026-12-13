package com.machiguide.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.machiguide.dto.Result;
import com.machiguide.dto.UserDTO;
import com.machiguide.entity.BlogComments;
import com.machiguide.entity.User;
import com.machiguide.mapper.BlogCommentsMapper;
import com.machiguide.service.IBlogCommentsService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.machiguide.service.IBlogService;
import com.machiguide.service.IUserService;
import com.machiguide.utils.SystemConstants;
import com.machiguide.utils.UserHolder;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.List;

@Service
public class BlogCommentsServiceImpl extends ServiceImpl<BlogCommentsMapper, BlogComments> implements IBlogCommentsService {

    @Resource
    private IBlogService blogService;
    @Resource
    private IUserService userService;

    @Override
    public Result addBlogComment(BlogComments comment) {
        // 1.1 Get the logged-in user
        Long userId = UserHolder.getUser().getId();
        // 1.2 Basic validation: content and target blog are required
        if (StrUtil.isBlank(comment.getContent())) {
            return Result.fail("Comment cannot be empty");
        }
        if (comment.getBlogId() == null) {
            return Result.fail("Missing blog id");
        }
        // 1.3 Confirm the commented blog exists to avoid orphan comments
        if (blogService.getById(comment.getBlogId()) == null) {
            return Result.fail("Blog not found");
        }

        // 1.4 Fill in fields on the server: never trust values sent by the frontend
        comment.setUserId(userId);
        comment.setStatus(0);
        comment.setLiked(0); // initial like count
        if (comment.getParentId() == null) {
            comment.setParentId(0L);  // parentId not provided -> treat as a top-level comment (parent_id=0)
        }
        // Note: for a reply, the frontend sends parentId (id of the top-level comment) and answerId (id of the comment being replied to)

        // 1.5 Write into DB
        boolean isSuccess = save(comment);
        if (!isSuccess) {
            return Result.fail("Failed to post comment");
        }
        // 1.6 Return the new comment id
        return Result.ok(comment.getId());
    }

    // ============ 2. Query top-level comments of a blog ============
    @Override
    public Result queryCommentsByBlogId(Long blogId, Integer current) {
        // 2.1 Page through top-level comments: blog_id=? and parent_id=0 and status=normal, ordered by time ascending
        Page<BlogComments> page = query()
                .eq("blog_id", blogId)
                .eq("parent_id", 0)
                .eq("status", 0)
                .orderByAsc("create_time")
                .page(new Page<>(current, SystemConstants.DEFAULT_PAGE_SIZE));
        List<BlogComments> records = page.getRecords();
        if(records.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }
        // 2.2 Fill in each commenter's nickname/avatar (and the replied-to user's nickname)
        records.forEach(this::fillCommentUser);
        // 2.3 Return the list + total (the frontend needs total for pagination)
        return Result.ok(records, page.getTotal());
    }

    // ============ 3. Query replies under a top-level comment ============
    @Override
    public Result queryCommentReplies(Long parentId, Integer current) {
        Page<BlogComments> page = query()
                .eq("parent_id", parentId)
                .eq("status", 0)
                .orderByAsc("create_time")
                .page(new Page<>(current, SystemConstants.DEFAULT_PAGE_SIZE));
        List<BlogComments> records = page.getRecords();
        if(records.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }
        records.forEach(this::fillCommentUser);
        return Result.ok(records, page.getTotal());
    }


    /**
     * Fill non-database fields: commenter nickname/avatar; for a reply, also the replied-to user's nickname.
     */
    private void fillCommentUser(BlogComments comment) {
        // (1) Commenter info
        User user = userService.getById(comment.getUserId());
        if (user != null) {
            comment.setUserName(user.getNickName());
            comment.setUserIcon(user.getIcon());
        }
        // (2) If answerId is set, this is a reply: look up the author nickname of the comment being replied to
        //    the replied-to user of a top-level comment is null
        Long answerId = comment.getAnswerId();
        if (answerId != null) {
            BlogComments answer = this.getById(answerId);
            if (answer != null) {
                User answerUser = userService.getById(answer.getUserId());
                if(answerUser != null) {
                    comment.setAnswerUserName(answerUser.getNickName());
                }
            }
        }

    }


}
