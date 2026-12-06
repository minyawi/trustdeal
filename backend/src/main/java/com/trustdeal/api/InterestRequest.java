package com.trustdeal.api;

import java.math.BigDecimal;

public record InterestRequest(String type, String value, BigDecimal maxPrice) {
}
