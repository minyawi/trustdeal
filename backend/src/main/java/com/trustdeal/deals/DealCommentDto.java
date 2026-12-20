package com.trustdeal.deals;

import java.time.LocalDateTime;

public record DealCommentDto(
        Long id,
        Long parentId,
        String authorName,
        String content,
        LocalDateTime createdAt,
        long likes,
        boolean likedByMe
) {}
