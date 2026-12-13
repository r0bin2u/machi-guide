package com.machiguide.service.impl;

import cn.hutool.json.JSONUtil;
import com.machiguide.dto.Result;
import com.machiguide.entity.ShopType;
import com.machiguide.mapper.ShopTypeMapper;
import com.machiguide.service.IShopTypeService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.machiguide.utils.CacheClient;
import com.machiguide.utils.RedisConstants;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class ShopTypeServiceImpl extends ServiceImpl<ShopTypeMapper, ShopType> implements IShopTypeService {

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Override
    public Result queryList() {
        List<String> shopTypes = stringRedisTemplate.opsForList().range(RedisConstants.CACHE_SHOP_TYPE_KEY, 0, -1);
        if (!shopTypes.isEmpty()) {
            List<ShopType> tmp = new ArrayList<>();
            for (String type : shopTypes) {
                ShopType shopType = JSONUtil.toBean(type, ShopType.class);
                tmp.add(shopType);
            }
            return Result.ok(tmp);
        }
        List<ShopType> tmp = query().orderByAsc("sort").list();
        if (tmp.isEmpty()) {
            return Result.fail("Shop type doesn't exist");
        }
        for (ShopType shopType : tmp) {
            String jsonStr = JSONUtil.toJsonStr(shopType);
            shopTypes.add(jsonStr);
        }
        stringRedisTemplate.opsForList().rightPushAll(RedisConstants.CACHE_SHOP_TYPE_KEY, shopTypes);
        return Result.ok(tmp);
    }
}
