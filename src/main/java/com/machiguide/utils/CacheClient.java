package com.machiguide.utils;

import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static com.machiguide.utils.RedisConstants.*;

@Component
@Slf4j
public class CacheClient {

    private final StringRedisTemplate stringRedisTemplate;

    public CacheClient(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    public void set(String key, Object value, Long time, TimeUnit unit) {
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(value), time, unit);
    }

    public void setWithLogicalExpire(String key, Object value, Long time, TimeUnit unit) {
        RedisData redisData = new RedisData();
        redisData.setData(value);
        redisData.setExpireTime(LocalDateTime.now().plusSeconds(unit.toSeconds(time)));

        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(redisData));
    }

    public <R, ID> R queryWithPassThrough(
            String keyPrefix, ID id, Class<R> type, Function<ID, R> dbFallback, Long time, TimeUnit unit) {
        String key = keyPrefix + id;
        //Query Redis first; the key is a fixed prefix + shop id
        String json = stringRedisTemplate.opsForValue().get(key);
        //If not blank (cache hit), convert to Shop and return it directly
        if (StrUtil.isNotBlank(json)) {
            return JSONUtil.toBean(json, type);
        }
        if (json != null) {
            return null;
        }
        //Otherwise, query the database
        R r = dbFallback.apply(id);
        //Not found: write an empty value to Redis
        if (r == null) {
            stringRedisTemplate.opsForValue().set(key, "", CACHE_NULL_TTL, TimeUnit.MINUTES);
            return null;
        }
        // Found: store it in Redis and set the TTL
        this.set(key, r, time, unit);
        //Finally, return the shop info to the frontend
        return r;
    }

    private static final ExecutorService CACHE_REBUILD_EXECUTOR = Executors.newFixedThreadPool(10);

    public <R, ID> R queryWithLogicalExpire(
            String keyPrefix, ID id, Class<R> type, Function<ID, R> dbFallback, Long time, TimeUnit unit) {
        String key = keyPrefix + id;
        String json = stringRedisTemplate.opsForValue().get(key);
        if (json == null) {
            return queryAndSetWithLogicalExpire(key, id, dbFallback, time, unit);
        }
        if (StrUtil.isBlank(json)) {
            return null;
        }
        RedisData redisData = JSONUtil.toBean(json, RedisData.class);
        LocalDateTime expireTime = redisData.getExpireTime();
        if (expireTime == null || redisData.getData() == null) {
            return queryAndSetWithLogicalExpire(key, id, dbFallback, time, unit);
        }
        R r = JSONUtil.toBean((JSONObject) redisData.getData(), type);

        if(expireTime.isAfter(LocalDateTime.now())) {
            return r;
        }

        String lockKey = LOCK_SHOP_KEY + id;
        boolean isLock = tryLock(lockKey);

        if (isLock) {
            boolean rebuildSubmitted = false;
            try {
                String latestJson = stringRedisTemplate.opsForValue().get(key);
                if (StrUtil.isBlank(latestJson)) {
                    return null;
                }
                RedisData latestData = JSONUtil.toBean(latestJson, RedisData.class);
                LocalDateTime latestExpireTime = latestData.getExpireTime();
                if (latestExpireTime != null && latestData.getData() != null
                        && latestExpireTime.isAfter(LocalDateTime.now())) {
                    return JSONUtil.toBean((JSONObject) latestData.getData(), type);
                }

                CACHE_REBUILD_EXECUTOR.submit(() -> {
                    try {
                        queryAndSetWithLogicalExpire(key, id, dbFallback, time, unit);
                    } catch (Exception e) {
                        log.error("Failed to rebuild cache for key {}", key, e);
                    } finally {
                        unLock(lockKey);
                    }
                });
                rebuildSubmitted = true;
            } catch (RuntimeException e) {
                log.error("Failed to submit cache rebuild task for key {}", key, e);
            } finally {
                if (!rebuildSubmitted) {
                    unLock(lockKey);
                }
            }
        }

        return r;
    }

    private <R, ID> R queryAndSetWithLogicalExpire(
            String key, ID id, Function<ID, R> dbFallback, Long time, TimeUnit unit) {
        R r = dbFallback.apply(id);
        if (r == null) {
            stringRedisTemplate.opsForValue().set(key, "", CACHE_NULL_TTL, TimeUnit.MINUTES);
            return null;
        }
        this.setWithLogicalExpire(key, r, time, unit);
        return r;
    }

    public <R, ID> R queryWithMutex(
            String keyPrefix, ID id, Class<R> type, Function<ID, R> dbFallback, Long time, TimeUnit unit) {
        String key = keyPrefix + id;
        String json = stringRedisTemplate.opsForValue().get(key);
        if (StrUtil.isNotBlank(json)) {
            return JSONUtil.toBean(json, type);
        }
        // Check whether the cache hit is an empty string
        if (json != null) {
            return null;
        }

        // Rebuild the cache
        // 1. Acquire the mutex lock
        String lockKey = LOCK_SHOP_KEY  + id;
        R r = null;
        try {
            boolean isLock = tryLock(lockKey);
            // 2. Check whether the lock was acquired
            if (!isLock) {
                // 3. Failed: sleep and retry
                Thread.sleep(50);
                return queryWithMutex(keyPrefix, id, type, dbFallback, time, unit);
            }
            // 4. Acquired: query the database by id
            r = dbFallback.apply(id);
            // 5. No such id in the database: return an error
            if (r == null) {
                // Write null value into Redis
                stringRedisTemplate.opsForValue().set(key, "", CACHE_NULL_TTL, TimeUnit.MINUTES);
                // Return error message
                return null;
            }
            // 6. Found in the database: write to Redis
            this.set(key, r, time, unit);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } finally {
            // 7. Release the mutex lock
            unLock(lockKey);
        }
        // 8. Return
        return r;
    }

    // Redis SETNX lock with a TTL
    private boolean tryLock(String key) {
        Boolean flag = stringRedisTemplate.opsForValue().setIfAbsent(key, "1", 10, TimeUnit.SECONDS);
        return BooleanUtil.isTrue(flag);
    }

    private void unLock(String key) {
        stringRedisTemplate.delete(key);
    }


}
