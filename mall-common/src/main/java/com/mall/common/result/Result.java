package com.mall.common.result;

import com.mall.common.trace.TraceIds;

import java.io.Serializable;

/**
 * 统一响应体。网关与所有微服务均返回该结构，前端只需判断 code == 0。
 */
public record Result<T>(int code, String message, T data, String traceId) implements Serializable {

    public static <T> Result<T> ok(T data) {
        return new Result<>(ErrorCode.SUCCESS.getCode(), ErrorCode.SUCCESS.getMessage(), data, TraceIds.current());
    }

    public static <T> Result<T> ok() {
        return ok(null);
    }

    public static <T> Result<T> fail(ErrorCode errorCode) {
        return new Result<>(errorCode.getCode(), errorCode.getMessage(), null, TraceIds.current());
    }

    public static <T> Result<T> fail(ErrorCode errorCode, String message) {
        return new Result<>(errorCode.getCode(), message, null, TraceIds.current());
    }

    public static <T> Result<T> fail(int code, String message) {
        return new Result<>(code, message, null, TraceIds.current());
    }

    public boolean isSuccess() {
        return code == ErrorCode.SUCCESS.getCode();
    }

    /** 下游返回值快速校验，失败直接抛业务异常。 */
    public T getDataOrThrow() {
        if (!isSuccess()) {
            throw new BizException(code, message);
        }
        return data;
    }
}
