package com.trustdeal.api;

import com.trustdeal.deals.DealDetailDto;
import com.trustdeal.deals.DealDto;
import com.trustdeal.deals.DealService;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/deals")
public class DealController {

    private final DealService dealService;

    public DealController(DealService dealService) {
        this.dealService = dealService;
    }

    @GetMapping
    public List<DealDto> list(@RequestParam(required = false) String category,
                              @RequestParam(required = false) BigDecimal maxPrice,
                              @RequestParam(required = false) Double minTrust,
                              @RequestParam(required = false) String q) {
        return dealService.findDeals(category, maxPrice, minTrust, q);
    }

    @GetMapping("/{id}")
    public DealDetailDto detail(@PathVariable Long id) {
        return dealService.getDeal(id);
    }
}
