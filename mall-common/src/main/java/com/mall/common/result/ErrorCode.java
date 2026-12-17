package com.mall.common.result;

/**
 * 全局错误码。前两位标识分类，后三位标识具体场景。
 * 40xxx 客户端错误；41xxx 认证鉴权；50xxx 服务端错误；51xxx 业务规则。
 */
public enum ErrorCode {

    SUCCESS(0, "OK"),

    PARAM_INVALID(40000, "参数校验失败"),
    BAD_REQUEST(40001, "请求格式错误"),
    DUPLICATE_REQUEST(40901, "重复请求，请勿重复提交"),
    DATA_CONFLICT(40900, "数据已被修改，请重试"),

    UNAUTHORIZED(40100, "未登录或登录已过期"),
    FORBIDDEN(40300, "无权访问该资源"),
    USER_NOT_FOUND(41301, "用户不存在"),
    USER_PASSWORD_ERROR(41302, "用户名或密码错误"),
    USER_DISABLED(41303, "账号已被禁用"),
    USER_EXISTS(41304, "用户名或手机号已被注册"),

    NOT_FOUND(40400, "资源不存在"),
    PRODUCT_NOT_FOUND(41401, "商品不存在或已下架"),
    ADDRESS_NOT_FOUND(41402, "收货地址不存在"),
    ORDER_NOT_FOUND(41403, "订单不存在"),
    PAYMENT_NOT_FOUND(41404, "支付单不存在"),

    STOCK_NOT_ENOUGH(51001, "商品库存不足"),
    STOCK_NOT_INITIALIZED(51002, "商品库存未初始化"),

    ORDER_STATUS_ILLEGAL(51201, "订单状态不允许该操作"),
    ORDER_AMOUNT_ILLEGAL(51202, "订单金额校验失败"),
    ORDER_EXPIRED(51203, "订单已超时关闭"),

    PAY_AMOUNT_MISMATCH(51401, "支付金额与订单金额不一致"),
    PAY_SIGN_INVALID(51402, "支付回调签名校验失败"),
    PAY_CHANNEL_ERROR(51403, "支付渠道异常"),

    RATE_LIMIT(42900, "请求过于频繁，请稍后再试"),
    REMOTE_CALL_ERROR(50200, "下游服务调用失败"),
    SYSTEM_ERROR(50000, "系统繁忙，请稍后重试");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}
