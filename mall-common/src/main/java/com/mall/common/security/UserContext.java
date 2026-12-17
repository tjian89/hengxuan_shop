package com.mall.common.security;

/**
 * 请求级登录态。业务代码通过 UserContext.userId() 取当前用户，避免层层透传。
 * 拦截器 afterCompletion 必须清理，防止线程池串号。
 */
public final class UserContext {

    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(LoginUser user) {
        HOLDER.set(user);
    }

    public static LoginUser get() {
        return HOLDER.get();
    }

    public static Long userId() {
        LoginUser user = HOLDER.get();
        return user == null ? null : user.userId();
    }

    /** 需要登录的接口使用该方法，缺失身份直接返回 40100。 */
    public static Long requireUserId() {
        Long userId = userId();
        if (userId == null) {
            throw new com.mall.common.result.BizException(com.mall.common.result.ErrorCode.UNAUTHORIZED);
        }
        return userId;
    }

    public static String username() {
        LoginUser user = HOLDER.get();
        return user == null ? null : user.username();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
