package com.machiguide.service.cache;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.github.benmanes.caffeine.cache.CacheLoader;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;
import com.machiguide.config.VoucherCacheProperties;
import com.machiguide.entity.Voucher;
import com.machiguide.mapper.VoucherMapper;
import com.machiguide.utils.RedisConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import javax.annotation.Resource;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class VoucherListCacheService {

    @Resource
    private VoucherMapper voucherMapper;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private VoucherCacheProperties cacheProperties;

    /**
     * Caffeine local cache:
     * key = shop ID
     * value = voucher list
     */
    private LoadingCache<Long, List<Voucher>> voucherListCache;

    @PostConstruct // Initialize the cache after Spring completes dependency injection.
    public void initCache() {
        voucherListCache = Caffeine.newBuilder()
                .maximumSize(1000)
                .refreshAfterWrite(
                        cacheProperties.getRefreshAfterWrite().toMillis(),
                        TimeUnit.MILLISECONDS
                )
                .expireAfterWrite(
                        cacheProperties.getExpireAfterWrite().toMillis(),
                        TimeUnit.MILLISECONDS
                )
                .build(new CacheLoader<Long, List<Voucher>>() {
                    @Override
                    public List<Voucher> load(Long shopId) {
                        return loadFromRedisThenDb(shopId);
                    }
                });
    }

    /**
     * Gets the voucher list for a shop using the configured cache mode.
     */
    public List<Voucher> getVoucherByShopId(Long shopId) {
        String mode = cacheProperties.getMode();

        switch (mode.toLowerCase(Locale.ROOT)) {
            case "mysql":
                return loadFromDb(shopId);

            case "redis":
                return loadFromRedisThenDb(shopId);

            case "caffeine":
            default:
                return voucherListCache.get(shopId);

        }
    }

    /**
     * Drops a shop's cached voucher list from Redis and Caffeine,
     * so a newly added voucher shows up on the next read.
     */
    public void evict(Long shopId) {
        if (shopId == null) {
            return;
        }
        stringRedisTemplate.delete(RedisConstants.CACHE_VOUCHER_LIST_KEY + shopId);
        voucherListCache.invalidate(shopId);
    }

    /**
     * Loads the voucher list from Redis.
     * Falls back to MySQL when Redis does not contain the data.
     */
    private List<Voucher> loadFromRedisThenDb(Long shopId) {
        String key = RedisConstants.CACHE_VOUCHER_LIST_KEY + shopId;

        // L2: read from Redis
        String json = stringRedisTemplate.opsForValue().get(key);

        if (StrUtil.isNotBlank(json)) {
            return JSONUtil.toList(json, Voucher.class);
        }

        // Redis miss: read from MySql
        List<Voucher> vouchers = loadFromDb(shopId);

        // Write non-empty results back to Redis
        if (CollectionUtil.isNotEmpty(vouchers)) {
            long ttlMillis = cacheProperties.getRedisTtl().toMillis();

            stringRedisTemplate.opsForValue().set(
                    key,
                    JSONUtil.toJsonStr(vouchers),
                    ttlMillis,
                    TimeUnit.MILLISECONDS
            );
        }
        return vouchers;
    }

    /**
     * Loads the voucher list directly from MySQL.
     */
    private List<Voucher> loadFromDb(Long shopId) {
        List<Voucher> vouchers = voucherMapper.queryVoucherOfShop(shopId);

        return vouchers == null ? Collections.emptyList() : vouchers;
    }



}
