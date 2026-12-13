package com.machiguide.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.machiguide.dto.Result;
import com.machiguide.entity.Shop;
import com.machiguide.mapper.ShopMapper;
import com.machiguide.service.IShopService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.machiguide.utils.CacheClient;
import com.machiguide.utils.SystemConstants;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.data.redis.domain.geo.Metrics;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static com.machiguide.utils.RedisConstants.*;

/**
 * <p>
 *  Service implementation class
 * </p>
 */
@Service
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop> implements IShopService {

    @Autowired
    private StringRedisTemplate stringRedisTemplate;
    @Autowired
    private CacheClient cacheClient;

    @Override
    public Result queryById(Long id) {
        // Cache penetration
        // Shop shop = cacheClient
        //        .queryWithPassThrough(CACHE_SHOP_KEY, id, Shop.class, this::getById, CACHE_SHOP_TTL, TimeUnit.MINUTES);

        // Solve cache breakdown using mutual exclusion
        // Shop shop = cacheClient
        //        .queryWithMutex(CACHE_SHOP_KEY, id, Shop.class, this::getById, CACHE_SHOP_TTL, TimeUnit.MINUTES);

        // Solve cache breakdown using logical expire
        Shop shop = cacheClient
                .queryWithLogicalExpire(CACHE_SHOP_KEY, id, Shop.class, this::getById, 20L, TimeUnit.MINUTES);

        if(shop == null) {
            return Result.fail("Shop doesn't exist");
        }

        return Result.ok(shop);
    }

    @Override
    public Result saveShop(Shop shop) {
        // 1. Save to the database
        save(shop);
        // 2. Add the shop to the GEO index of its type, so it shows up in "nearby shops"
        if (shop.getTypeId() != null && shop.getX() != null && shop.getY() != null) {
            stringRedisTemplate.opsForGeo().add(SHOP_GEO_KEY + shop.getTypeId(),
                    new Point(shop.getX(), shop.getY()), shop.getId().toString());
        }
        return Result.ok(shop.getId());
    }

    @Override
    @Transactional
    public Result update(Shop shop) {
        Long id = shop.getId();
        if (id == null) {
            return Result.fail("Shop id cannot be empty");
        }
        // 1. First modify database
        updateById(shop);
        // 2. Then delete redis cache
        stringRedisTemplate.delete(CACHE_SHOP_KEY + shop.getId());
        return Result.ok();
    }

    @Override
    public Result queryShopByType(Integer typeId, Integer current, Double x, Double y) {
        // 1. Determine whether a coordinate-based query is required.
        if(x == null || y == null) {
            // No need for a coordinate-based query
            // Paginated query according to type
            Page<Shop> page = query()
                    .eq("type_id", typeId)
                    .page(new Page<>(current, SystemConstants.DEFAULT_PAGE_SIZE));
            return Result.ok(page.getRecords());
        }
        // 2. Calculate pagination parameters
        int from = (current - 1) * SystemConstants.DEFAULT_PAGE_SIZE;
        int end = current * SystemConstants.DEFAULT_PAGE_SIZE;

        // 3. Query redis, sort by distance and paginate. Results: shopId, distance
        String key = SHOP_GEO_KEY + typeId;
        // GEOSEARCH key BYLONLAT x y BYRADIUS 10 WITHDISTANCE
        GeoResults<RedisGeoCommands.GeoLocation<String>> results = stringRedisTemplate.opsForGeo().search(key,
                GeoReference.fromCoordinate(x, y),
                new Distance(5000, Metrics.METERS),
                RedisGeoCommands.GeoSearchCommandArgs.newGeoSearchArgs().includeDistance().limit(end));
        
        // 4. Parse id
        if (results == null) {
            return Result.ok();
        }
        List<GeoResult<RedisGeoCommands.GeoLocation<String>>> list = results.getContent();
        if (list.size() <= from) {
            // No more records after skipping "from"
            return Result.ok(Collections.emptyList());
        }
        //4.1 Truncate "from ~ end" part
        List<Long> ids = new ArrayList<>(list.size());
        Map<String, Distance> distanceMap = new HashMap<>(list.size());
        list.stream().skip(from).forEach(result -> {
            // 4.2 Get shop id
            String shopIdStr = result.getContent().getName();
            ids.add(Long.valueOf(shopIdStr));
            // 4.3 Get distance
            Distance distance = result.getDistance();
            distanceMap.put(shopIdStr, distance);
        });

        // 5. Query shop using id
        String idStr = StrUtil.join(",", ids);
        List<Shop> shops = query().in("id", ids).last("ORDER BY FIELD(id," + idStr + ")").list();
        for (Shop shop : shops) {
            shop.setDistance(distanceMap.get(shop.getId().toString()).getValue());
        }
        // 6. Return
        return Result.ok(shops);

    }


}
