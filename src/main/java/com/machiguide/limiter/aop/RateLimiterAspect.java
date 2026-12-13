package com.machiguide.limiter.aop;

import com.machiguide.limiter.annotation.RateLimiter;
import com.machiguide.limiter.exception.RateLimitException;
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
import java.util.Collections;

@Slf4j
@Aspect
@Component
public class RateLimiterAspect {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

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
        log.info("Entering rate-limiting aspect logic!!!");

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

        log.info("key:{}, window:{}, limit:{}", key, window, limit);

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
                keyBuilder.append(":user:").append(getCurrentUserId());
                break;
            case METHOD:
            default:
                // METHOD-level rate limiting uses default key
                break;
        }
        return keyBuilder.toString();
    }

    /**
     * Gets the current user ID.
     */
    private String getCurrentUserId() {
        // This is currently a placeholder implementation.
        // It can later be replaced with the actual authentication context.
        return "anonymous";  // Return anonymous user in default
    }

    /**
     * Gets the client IP address.
     * It checks the following sources in order:
     * 1. X-Forwarded-For
     * 2. Proxy-Client-IP
     * 3. WL-Proxy-Client-IP
     * 4. Finally, it falls back to request.getRemoteAddr()
     */
    private String getClientIp() {
        HttpServletRequest request =  ((ServletRequestAttributes) RequestContextHolder.getRequestAttributes()).getRequest();
        String ip = request.getHeader("X-Forwarded-For");

        if (ip == null || ip.length() == 0 || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("Proxy-Client-IP");
        }

        if (ip ==  null || ip.length() == 0 || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("WL-Proxy-Client-IP");
        }

        if (ip == null || ip.length() == 0 || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        }

        return ip;
    }

}
