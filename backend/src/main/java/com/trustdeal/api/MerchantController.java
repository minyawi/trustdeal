package com.trustdeal.api;

import com.trustdeal.domain.Merchant;
import com.trustdeal.repo.MerchantRepository;
import com.trustdeal.trust.TrustEngine;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Comparator;
import java.util.List;

@RestController
@RequestMapping("/api/merchants")
public class MerchantController {

    private final MerchantRepository merchantRepository;
    private final TrustEngine trustEngine;

    public MerchantController(MerchantRepository merchantRepository, TrustEngine trustEngine) {
        this.merchantRepository = merchantRepository;
        this.trustEngine = trustEngine;
    }

    @GetMapping
    public List<MerchantTrustDto> list() {
        return merchantRepository.findAll().stream()
                .map(this::toDto)
                .sorted(Comparator.comparingDouble((MerchantTrustDto d) -> d.trust().score()).reversed())
                .toList();
    }

    private MerchantTrustDto toDto(Merchant merchant) {
        return new MerchantTrustDto(
                merchant.getId(),
                merchant.getName(),
                merchant.getDomain(),
                merchant.getDescription(),
                trustEngine.compute(merchant)
        );
    }
}
