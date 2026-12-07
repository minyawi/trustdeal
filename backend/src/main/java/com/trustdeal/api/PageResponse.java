package com.trustdeal.api;

import java.util.List;

public record PageResponse<T>(
        List<T> items,
        int page,
        int size,
        long total,
        int totalPages
) {
    public static <T> PageResponse<T> of(List<T> items, int page, int size, long total) {
        int safeSize = size <= 0 ? 20 : size;
        int totalPages = (int) Math.max(1, Math.ceil(total / (double) safeSize));
        return new PageResponse<>(items, page, safeSize, total, totalPages);
    }
}
