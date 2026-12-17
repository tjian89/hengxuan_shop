package com.mall.common.result;

import java.util.List;

/**
 * 统一分页结构。records 已是 VO/DTO，不直接暴露实体。
 */
public record PageResult<T>(List<T> records, long total, long current, long size) {

    public static <T> PageResult<T> of(List<T> records, long total, long current, long size) {
        return new PageResult<>(records, total, current, size);
    }

    public long pages() {
        return size <= 0 ? 0 : (total + size - 1) / size;
    }
}
