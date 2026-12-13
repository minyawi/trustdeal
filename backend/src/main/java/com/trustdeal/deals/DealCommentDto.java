package com.trustdeal.deals;

import java.time.LocalDateTime;

public record DealCommentDto(
        Long id,
        String authorName,
        String content,
        LocalDateTime createdAt
) {}
