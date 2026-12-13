package com.machiguide.config;

import com.machiguide.dto.Result;
import com.machiguide.limiter.exception.RateLimitException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Slf4j
@RestControllerAdvice
public class WebExceptionAdvice {

    // Being rate-limited is expected, not a server error: return the limiter's own message
    @ExceptionHandler(RateLimitException.class)
    public Result handleRateLimitException(RateLimitException e) {
        return Result.fail(e.getMessage());
    }

    // Handles runtime exceptions, records the error log,
    // and returns the exception message to the client.
    @ExceptionHandler(RuntimeException.class)
    public Result handleRuntimeException(RuntimeException e) {
        log.error(e.toString(), e);
        return Result.fail("Server error:" + e.getMessage());
    }
}
