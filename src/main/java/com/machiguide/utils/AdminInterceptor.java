package com.machiguide.utils;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.machiguide.dto.Result;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Lets requests to @AdminOnly endpoints through only when the X-Admin-Token header
 * matches the ADMIN_TOKEN environment variable. While ADMIN_TOKEN is unset, those endpoints are closed.
 */
@Component
public class AdminInterceptor implements HandlerInterceptor {

    @Value("${machi-guide.admin-token:}")
    private String adminToken;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (!(handler instanceof HandlerMethod) || !((HandlerMethod) handler).hasMethodAnnotation(AdminOnly.class)) {
            return true;
        }
        if (StrUtil.isBlank(adminToken)) {
            return reject(response, "Admin endpoints are disabled: set the ADMIN_TOKEN environment variable to enable them");
        }
        String token = request.getHeader("X-Admin-Token");
        // Constant-time comparison, so the response time does not reveal how much of the token matched
        if (token == null || !MessageDigest.isEqual(
                adminToken.getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8))) {
            return reject(response, "Missing or invalid X-Admin-Token header");
        }
        return true;
    }

    private boolean reject(HttpServletResponse response, String message) throws Exception {
        response.setStatus(403);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(JSONUtil.toJsonStr(Result.fail(message)));
        return false;
    }
}
