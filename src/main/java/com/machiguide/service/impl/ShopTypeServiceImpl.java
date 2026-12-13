package com.machiguide.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.machiguide.dto.Result;
import com.machiguide.entity.ShopType;
import com.machiguide.mapper.ShopTypeMapper;
import com.machiguide.service.IShopTypeService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.machiguide.utils.RedisConstants;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ShopTypeServiceImpl extends ServiceImpl<ShopTypeMapper, ShopType> implements IShopTypeService {

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Override
    public Result queryList() {
        String json = stringRedisTemplate.opsForValue().get(RedisConstants.CACHE_SHOP_TYPE_KEY);
        if (StrUtil.isNotBlank(json)) {
            return Result.ok(JSONUtil.toList(json, ShopType.class));
        }
        List<ShopType> tmp = query().orderByAsc("sort").list();
        if (tmp.isEmpty()) {
            return Result.fail("Shop type doesn't exist");
        }
        // Cache the whole list as one JSON string: a single SET is atomic, so two requests
        // that miss the cache at the same time cannot write the list twice
        stringRedisTemplate.opsForValue().set(RedisConstants.CACHE_SHOP_TYPE_KEY, JSONUtil.toJsonStr(tmp));
        return Result.ok(tmp);
    }
}
