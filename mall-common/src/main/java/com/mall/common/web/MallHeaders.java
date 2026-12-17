package com.mall.common.web;

/**
 * 服务间传递身份与链路的请求头常量。网关会先剥离客户端伪造的同名头再注入。
 */
public final class MallHeaders {

    public static final String AUTHORIZATION = "Authorization";
    public static final String USER_ID = "X-User-Id";
    public static final String USER_NAME = "X-User-Name";
    public static final String TRACE_ID = "X-Trace-Id";
    public static final String INTERNAL_CALL = "X-Internal-Call";

    private MallHeaders() {
    }
}
