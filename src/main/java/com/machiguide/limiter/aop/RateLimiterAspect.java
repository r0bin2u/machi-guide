package com.machiguide.limiter.aop;

import cn.hutool.core.util.StrUtil;
import com.machiguide.dto.UserDTO;
import com.machiguide.limiter.annotation.RateLimiter;
import com.machiguide.limiter.exception.RateLimitException;
import com.machiguide.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

@Slf4j
@Aspect
@Component
public class RateLimiterAspect {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    // Addresses of a proxy (Nginx) on the same machine
    private static final Set<String> LOOPBACK_ADDRESSES =
            new HashSet<>(Arrays.asList("127.0.0.1", "0:0:0:0:0:0:0:1", "::1"));

    // Rate limit lua script
    private static final DefaultRedisScript<Long> SLIDING_WINDOW_SCRIPT;

    static {
        SLIDING_WINDOW_SCRIPT = new DefaultRedisScript<>();
        SLIDING_WINDOW_SCRIPT.setLocation(new ClassPathResource("limiter.lua"));
        SLIDING_WINDOW_SCRIPT.setResultType(Long.class);

    }

    // Intercept methods annotated with @RateLimiter before execution
    @Before("@annotation(rateLimiter)")
    public void doBefore(JoinPoint point, RateLimiter rateLimiter) {
        log.debug("Entering rate-limiting aspect logic");

        // Retrieve the parameters defined in the annotation
        String key = rateLimiter.key();
        long window = rateLimiter.window();
        long limit = rateLimiter.limit();

        // Build the complete rate-limiting key
        String fullKey = buildRateLimitKey(point, rateLimiter, key);

        // Execute the rate-limiting Lua script
        Long result = executeSlidingWindowScript(fullKey, window, limit);

        // A return value of 0 indicates that the request has been rate-limited
        if (result != null && result == 0) {
            throw new RateLimitException(rateLimiter.message());
        }
    }

    /**
     * Executes the sliding-window rate-limiting Lua script.
     *
     * @param key    the rate-limiting key
     * @param window the time window in seconds
     * @param limit  the maximum number of requests allowed
     * @return the number of requests in the current window, or 0 if rate-limited
     */
    private Long executeSlidingWindowScript(String key, Long window, Long limit) {
        long now = System.currentTimeMillis();

        log.debug("key:{}, window:{}, limit:{}", key, window, limit);

        return stringRedisTemplate.execute(
                SLIDING_WINDOW_SCRIPT,
                Collections.singletonList(key),
                window.toString(),
                limit.toString(),
                Long.toString(now)
        );
    }

    /**
     * Builds the complete rate-limiting key.
     * @param point
     * @param rateLimiter
     * @param baseKey
     * @return
     */
    private String buildRateLimitKey(JoinPoint point, RateLimiter rateLimiter, String baseKey) {
        StringBuilder keyBuilder = new StringBuilder(baseKey);

        MethodSignature signature = (MethodSignature) point.getSignature();
        Method method = signature.getMethod();

        // Append the class name and method name to the default key
        keyBuilder.append(method.getDeclaringClass().getName())
                .append(":")
                .append(method.getName());

        // Append an additional value(dimension) according to the rate-limiting dimension
        switch (rateLimiter.type()) {
            case IP:
                keyBuilder.append(":ip:").append(getClientIp());
                break;
            case USER:
                UserDTO user = UserHolder.getUser();
                if (user != null) {
                    keyBuilder.append(":user:").append(user.getId());
                } else {
                    // Not logged in: fall back to the caller's IP
                    keyBuilder.append(":ip:").append(getClientIp());
                }
                break;
            case METHOD:
            default:
                // METHOD-level rate limiting uses default key
                break;
        }
        return keyBuilder.toString();
    }

    /**
     * Gets the client IP address.
     * Behind Nginx every request comes from the local machine, so the address Nginx sets in
     * X-Real-IP is used then (Nginx overwrites any X-Real-IP the client sent). Any other caller
     * is identified by its own address. X-Forwarded-For and similar headers are not trusted,
     * since clients can set them to anything.
     */
    private String getClientIp() {
        HttpServletRequest request =  ((ServletRequestAttributes) RequestContextHolder.getRequestAttributes()).getRequest();
        String remoteAddr = request.getRemoteAddr();
        String realIp = request.getHeader("X-Real-IP");
        if (StrUtil.isNotBlank(realIp) && LOOPBACK_ADDRESSES.contains(remoteAddr)) {
            return realIp;
        }
        return remoteAddr;
    }

}
