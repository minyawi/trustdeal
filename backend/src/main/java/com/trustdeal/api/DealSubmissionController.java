package com.trustdeal.api;

import com.trustdeal.deals.DealSubmissionRequest;
import com.trustdeal.deals.DealSubmissionResult;
import com.trustdeal.deals.DealSubmissionService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/deals")
public class DealSubmissionController {

    private final DealSubmissionService service;

    public DealSubmissionController(DealSubmissionService service) {
        this.service = service;
    }

    @PostMapping("/submit")
    public DealSubmissionResult submit(@RequestBody DealSubmissionRequest request,
                                       @RequestParam(required = false) String userId) {
        return service.submit(request, userId == null || userId.isBlank() ? "demo" : userId);
    }
}
