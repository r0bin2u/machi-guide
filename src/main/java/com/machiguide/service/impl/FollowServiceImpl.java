package com.machiguide.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.machiguide.dto.Result;
import com.machiguide.dto.UserDTO;
import com.machiguide.entity.Follow;
import com.machiguide.entity.User;
import com.machiguide.mapper.FollowMapper;
import com.machiguide.service.IFollowService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.machiguide.service.IUserService;
import com.machiguide.utils.UserHolder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class FollowServiceImpl extends ServiceImpl<FollowMapper, Follow> implements IFollowService {

    @Autowired
    private StringRedisTemplate stringRedisTemplate;
    @Autowired
    private IUserService userService;

    @Override
    public Result follow(Long followUserId, Boolean isFollow) {
        // 1. Get logged-in user
        Long userId = UserHolder.getUser().getId();
        String key = "follows:" + userId;
        if (userId.equals(followUserId)) {
            return Result.fail("You cannot follow yourself");
        }

        // 2. Check whether to follow or unfollow the user
        if(isFollow) {
            // 3. Follow, add new data
            Follow follow = new Follow();
            follow.setUserId(userId);
            follow.setFollowUserId(followUserId);
            try {
                save(follow);
            } catch (DuplicateKeyException e) {
                // Already following: the unique index on (user_id, follow_user_id) rejected a second row
            }
            // Put id of following user into Redis set
            stringRedisTemplate.opsForSet().add(key, followUserId.toString());
        }else{
            // 4. Unfollow, delete data: delete from tb_follow where user_id = ? and follow_user_id = ?
            boolean isSuccess = remove(new QueryWrapper<Follow>().eq("user_id", userId).eq("follow_user_id", followUserId));

            if(isSuccess) {
                // Remove id of following user from Redis set
                stringRedisTemplate.opsForSet().remove(key, followUserId.toString());
            }
        }
        return Result.ok();
    }

    @Override
    public Result isFollow(Long followUserId) {
        // 1. Get logged-in user
        Long userId = UserHolder.getUser().getId();
        // 2. Query whether the user is following: select * from tb_follow where user_id = ? and follow_user_id = ?
        Integer count = query().eq("user_id", userId).eq("follow_user_id", followUserId).count();
        // 3. Check
        return Result.ok(count > 0);
    }

    @Override
    public Result followCommons(Long id) {
        // 1. Get current user
        Long userId = UserHolder.getUser().getId();
        String key = "follows:" + userId;
        // 2. Get intersection
        String key2 = "follows:" + id;
        Set<String> intersect = stringRedisTemplate.opsForSet().intersect(key, key2);
        if (intersect == null || intersect.isEmpty()) {
            // No intersection
            return Result.ok(Collections.emptyList());
        }
        // 3. Parse id set
        List<Long> ids = intersect.stream().map(Long::valueOf).collect(Collectors.toList());
        // 4. Query user and return UserDTO entity
        List<UserDTO> users = userService.listByIds(ids)
                .stream()
                .map(user -> BeanUtil.copyProperties(user, UserDTO.class))
                .collect(Collectors.toList());
        return Result.ok(users);
    }
}
