package com.mall.common.result;

/**
 * 业务异常。业务代码只抛该异常，由 GlobalExceptionHandler 统一转为 Result。
 * 不打印完整堆栈（可预期的业务失败），仅 warn 日志。
 */
public class BizException extends RuntimeException {

    private final int code;

    public BizException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.code = errorCode.getCode();
    }

    public BizException(ErrorCode errorCode, String message) {
        super(message);
        this.code = errorCode.getCode();
    }

    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static BizException of(ErrorCode errorCode, String message, Object... args) {
        return new BizException(errorCode, message.formatted(args));
    }
}
