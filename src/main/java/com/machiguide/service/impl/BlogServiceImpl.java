package com.machiguide.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.machiguide.dto.Result;
import com.machiguide.dto.ScrollResult;
import com.machiguide.dto.UserDTO;
import com.machiguide.entity.Blog;
import com.machiguide.entity.Follow;
import com.machiguide.entity.User;
import com.machiguide.mapper.BlogMapper;
import com.machiguide.service.IBlogService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.machiguide.service.IFollowService;
import com.machiguide.service.IUserService;
import com.machiguide.utils.RedisConstants;
import com.machiguide.utils.SystemConstants;
import com.machiguide.utils.UserHolder;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static java.lang.System.currentTimeMillis;

/**
 * <p>
 *  Service impl class
 * </p>
 */
@Service
public class BlogServiceImpl extends ServiceImpl<BlogMapper, Blog> implements IBlogService {

    @Resource
    private IUserService userService;
    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Resource
    private IFollowService followService;

    @Override
    public Result queryHotBlog(Integer current) {
        // Query by user
        Page<Blog> page = query()
                .orderByDesc("liked")
                .page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
        // Get the current page data
        List<Blog> records = page.getRecords();
        // Query the user
        records.forEach(blog -> {
            this.queryBlogUser(blog);
            this.isBlogLiked(blog);
        });
        return Result.ok(records);
    }

    @Override
    public Result queryBlogById(Long id) {
        // 1. Query blog
        Blog blog = getById(id);
        if(blog == null) {
            return Result.fail("Blog not found");
        }
        // 2. Query user related with the blog
        queryBlogUser(blog);

        // 3. Query where the blog has been liked
        isBlogLiked(blog);
        return Result.ok(blog);
    }

    private void isBlogLiked(Blog blog) {
        // 1. Get login user
        UserDTO user = UserHolder.getUser();
        if(user == null) {
            // If the user is not logged in, there is no need to check whether they have liked the post.
            return;
        }
        Long userId = user.getId();
        // 2. Check whether the current user has already liked it
        String key = RedisConstants.BLOG_LIKED_KEY  + blog.getId(); // use Blog id as Redis key
        Double score = stringRedisTemplate.opsForZSet().score(key, userId.toString());
        blog.setIsLike(score != null);
    }

    private void queryBlogUser(Blog blog) {
        Long userId = blog.getUserId();
        User user = userService.getById(userId);
        blog.setName(user.getNickName());
        blog.setIcon(user.getIcon());
    }

    @Override
    public Result likeBlog(Long id) {
        // 1. Get login user
        Long userId = UserHolder.getUser().getId();
        // 2. Check whether the current user has already liked it
        String key = RedisConstants.BLOG_LIKED_KEY + id; // use Blog id as Redis key
        Double score = stringRedisTemplate.opsForZSet().score(key, userId.toString());

        // 3. Allow the user to like the blog if they haven't already liked it
        //    Redis decides first: ZADD/ZREM only succeed for one of several concurrent clicks,
        //    so a double click cannot change the DB count twice
        if(score == null) {
            // 3.1 Save the user to Redis set: zadd key value score
            Boolean added = stringRedisTemplate.opsForZSet().add(key, userId.toString(), currentTimeMillis());
            if (BooleanUtil.isTrue(added)) {
                // 3.2 DB like +1; undo the Redis write if the blog does not exist
                boolean isSuccess = update().setSql("liked = liked + 1").eq("id", id).update();
                if (!isSuccess) {
                    stringRedisTemplate.opsForZSet().remove(key, userId.toString());
                }
            }

        }else {
            // 4. Cancel the like if they have already liked it.
            // 4.1 Remove the user from Redis set
            Long removed = stringRedisTemplate.opsForZSet().remove(key, userId.toString());
            if (removed != null && removed > 0) {
                // 4.2 DB like -1
                update().setSql("liked = liked - 1").eq("id", id).update();
            }
        }

        return Result.ok();
    }

    @Override
    public Result queryBlogLikes(Long id) {
        String key = RedisConstants.BLOG_LIKED_KEY + id; // use Blog id as Redis key
        // 1. Query top5 users : zrange key 0 4
        Set<String> top5 = stringRedisTemplate.opsForZSet().range(key, 0, 4);
        // avoid null pointer exception
        if(top5 == null || top5.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }
        // 2. Parse user id from query results
        List<Long> ids = top5.stream().map(Long::valueOf).collect(Collectors.toList());
        // 3. Query uer using user id
        String idStr = StrUtil.join(",", ids);
        //select * from tb_user where id in (ids[0], ids[1] ...) order by field(id, ids[0], ids[1] ...)
        List<UserDTO> userDTOS = userService.query()
                .in("id", ids).last("ORDER BY FIELD(id," + idStr + ")").list()
                .stream()
                .map(user -> BeanUtil.copyProperties(user, UserDTO.class))
                .collect(Collectors.toList());
        // 4. return
        return Result.ok(userDTOS);
    }

    @Override
    public Result saveBlog(Blog blog) {
        // 1. Get the logged-in user
        UserDTO user = UserHolder.getUser();
        blog.setUserId(user.getId());
        // 2. Save the blog post
        boolean isSuccess = save(blog);
        if (!isSuccess) {
            return Result.fail("Fail to create new blog");
        }
        // 3. Query all followers of blog author: select * from tb_follow where follow_user_id = ?
        List<Follow> follows = followService.query().eq("follow_user_id", user.getId()).list();
        // 4. Push blog id to all followers (Push mode)
        for (Follow follow: follows) {
            // 4.1 Get follower id
            Long userId = follow.getUserId();
            // 4.2 Push
            String key = RedisConstants.FEED_KEY + userId;
            stringRedisTemplate.opsForZSet().add(key, blog.getId().toString(), System.currentTimeMillis());
        }
        // 5. Return the id
        return Result.ok(blog.getId());
    }

    @Override
    public Result queryBlogOfFollow(Long max, Integer offset) {
        // 1. Get current use, one user one inbox
        Long userId = UserHolder.getUser().getId();
        // 2.Query inbox using user id: ZREVRANGEBYSCORE key Max Min WITHSCORES LIMIT offset count
        String key = RedisConstants.FEED_KEY + userId;
        Set<ZSetOperations.TypedTuple<String>> typedtuples = stringRedisTemplate.opsForZSet().reverseRangeByScoreWithScores(key, 0, max, offset, 2);
        // non-empty check
        if(typedtuples == null || typedtuples.isEmpty()) {
            return Result.ok();
        }

        // 3. Parse inbox data
        // blogId,
        // Score: minTime(time stamp),
        // offset(the number of elements equal to the minimum value in the previous result)
        List<Long> ids = new ArrayList<>(typedtuples.size());
        long minTime = 0; // Last score in typedtuples
        int os = 1;
        for (ZSetOperations.TypedTuple<String> tuple: typedtuples) {
            // 3.1 Get blogId
            String idStr = tuple.getValue();
            ids.add(Long.valueOf(idStr));
            // 3.2 Get score (time stamp)
            long time = tuple.getScore().longValue();
            // 3.3 Count the offset
            if (time == minTime) {
                os++;
            }else {
                minTime = time;
                os = 1;
            }
        }
        // 4. Query blog using blogId: Cursor-based paginated query
        String idStr = StrUtil.join(",", ids); // Ensure queried blogs in blogId ordering
        List<Blog> blogs = query().in("id", ids).last("ORDER BY FIELD(id," + idStr + ")").list();

        for (Blog blog : blogs) {
            // Provide additional blog-related information
            // 4.1 Query user related with the blog
            queryBlogUser(blog);
            // 4.2 Query where the blog has been liked
            isBlogLiked(blog);
        }

        // 5. Wrap and return
        ScrollResult r = new ScrollResult();
        r.setList(blogs);
        r.setOffset(os);
        r.setMinTime(minTime);

        return Result.ok(r);

    }

}
