package com.machiguide.limiter.annotation;

import java.lang.annotation.*;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RateLimiter {
    /**
     * RateLimiting key prefix
     */
    String key() default "rate_limit";

    /**
     * Time window size(s)
     */
    int window() default 10;

    /**
     * The number of allowed requests within time window
     */
    int limit() default 20;

    /**
     * Rate limit message
     */
    String message() default "The system is currently busy. Please try again later.";

    /**
     * Rate limit dimension (by METHOD in default)
     */
    LimitType type() default LimitType.METHOD;

    enum LimitType {
        /**
         * Rate limit by caller IP address
         */
        IP,
        /**
         * Rate limit by User id
         */
        USER,
        /**
         * Rate limit per method / Rate limit globally (default)
         */
        METHOD
    }
}
