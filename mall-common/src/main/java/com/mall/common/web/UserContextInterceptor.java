package com.mall.common.web;

import com.mall.common.security.LoginUser;
import com.mall.common.security.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 从网关下发的请求头还原登录用户。业务服务不重复验签（网关已验），只做身份上下文装配。
 */
public class UserContextInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String userId = request.getHeader(MallHeaders.USER_ID);
        if (userId != null && !userId.isBlank()) {
            String username = request.getHeader(MallHeaders.USER_NAME);
            UserContext.set(new LoginUser(Long.valueOf(userId), username == null ? "" : username));
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        UserContext.clear();
    }
}
