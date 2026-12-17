package com.mall.common.trace;

import org.slf4j.MDC;

import java.util.UUID;

/**
 * 链路 ID 统一存取。网关生成并通过 X-Trace-Id 透传，各服务落 MDC。
 */
public final class TraceIds {

    public static final String HEADER = "X-Trace-Id";
    public static final String MDC_KEY = "traceId";

    private TraceIds() {
    }

    public static String current() {
        return MDC.get(MDC_KEY);
    }

    public static String currentOrNew() {
        String traceId = MDC.get(MDC_KEY);
        if (traceId == null || traceId.isBlank()) {
            traceId = newTraceId();
            MDC.put(MDC_KEY, traceId);
        }
        return traceId;
    }

    public static String newTraceId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    public static void clear() {
        MDC.remove(MDC_KEY);
    }
}
