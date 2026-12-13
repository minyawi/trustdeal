package com.trustdeal.deals;

import com.trustdeal.trust.TrustScoreDto;

import java.util.List;

public record DealDetailDto(
        DealDto deal,
        List<PricePointDto> history,
        TrustScoreDto trust,
        DealSocialDto social,
        List<DealCommentDto> comments
) {
}
