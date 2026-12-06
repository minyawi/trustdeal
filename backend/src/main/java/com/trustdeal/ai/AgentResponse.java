package com.trustdeal.ai;

import com.trustdeal.deals.DealDto;

import java.util.List;

public record AgentResponse(
        String answer,
        List<DealDto> deals,
        List<String> steps
) {
}
