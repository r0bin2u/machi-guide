package com.machiguide.utils;

import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import cn.hutool.core.lang.UUID;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.Collections;
import java.util.concurrent.TimeUnit;

public class SimpleRedisLock implements ILock{

    private String name;
    private StringRedisTemplate stringRedisTemplate;

    private static final String KEY_PREFIX = "lock:";
    // Within the same JVM process, all threads share the same ID_PREFIX
    private static final String ID_PREFIX = UUID.randomUUID().toString(true) + "-";
    // Lua script initialization
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT; 
    static {
        UNLOCK_SCRIPT = new DefaultRedisScript<>();
        UNLOCK_SCRIPT.setLocation(new ClassPathResource("unlock.lua"));
        UNLOCK_SCRIPT.setResultType(Long.class);
    }

    public SimpleRedisLock(StringRedisTemplate stringRedisTemplate, String name) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.name = name;
    }

    @Override
    public boolean tryLock(Long timeoutSec) {
        String threadId = ID_PREFIX + Thread.currentThread().getId(); // Lock identifier

        // Acquire the lock with SET NX EX, set the expiration, and store the thread identifier (threadId)
        Boolean success = stringRedisTemplate.opsForValue()
                .setIfAbsent(KEY_PREFIX + name, threadId, timeoutSec, TimeUnit.SECONDS);
        return Boolean.TRUE.equals(success);
    }

    @Override
    public void unlock() {
        // Call the Lua script
        stringRedisTemplate.execute(
                UNLOCK_SCRIPT,
                Collections.singletonList(KEY_PREFIX + name),
                ID_PREFIX + Thread.currentThread().getId()
                );

    }

    /*@Override
    public void unlock() {
        // Get the thread identifier
        String threadId = ID_PREFIX + Thread.currentThread().getId();
        // Get the identifier stored in the lock
        String id = stringRedisTemplate.opsForValue().get(KEY_PREFIX + name);
        // Check whether the identifiers match
        if (threadId.equals(id)) {
            // Release the lock
            stringRedisTemplate.delete(KEY_PREFIX + name);
        }
    }*/
}
