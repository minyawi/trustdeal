package com.trustdeal.deals;

public record DealSocialDto(
        int temperature,
        int hotVotes,
        int coldVotes,
        long commentsCount,
        Integer myVote
) {}
