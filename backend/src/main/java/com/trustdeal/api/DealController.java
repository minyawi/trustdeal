package com.trustdeal.api;

import com.trustdeal.deals.DealDetailDto;
import com.trustdeal.deals.DealDto;
import com.trustdeal.deals.DealService;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/deals")
public class DealController {

    private final DealService dealService;

    public DealController(DealService dealService) {
        this.dealService = dealService;
    }

    @GetMapping
    public PageResponse<DealDto> list(@RequestParam(required = false) String category,
                              @RequestParam(required = false) BigDecimal maxPrice,
                              @RequestParam(required = false) Double minTrust,
                              @RequestParam(required = false) String q,
                              @RequestParam(required = false) Boolean featured,
                              @RequestParam(required = false) Boolean promo,
                              @RequestParam(required = false) String country,
                              @RequestParam(required = false) Long interestId,
                              @RequestParam(defaultValue = "0") int page,
                              @RequestParam(defaultValue = "20") int size) {
        // Par défaut : deals mis en avant, promotions vérifiées, pays France.
        Boolean featuredOnly = (featured == null) ? Boolean.TRUE : featured;
        Boolean promoOnly = (promo == null) ? Boolean.TRUE : promo;
        String countryFilter = (country == null || country.isBlank()) ? "FR" : country;
        return dealService.findDeals(category, maxPrice, minTrust, q,
                featuredOnly, promoOnly, countryFilter, interestId, page, size);
    }

    @GetMapping("/{id}")
    public DealDetailDto detail(@PathVariable Long id) {
        return dealService.getDeal(id);
    }
}
