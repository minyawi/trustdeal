package com.trustdeal.api;

import com.trustdeal.domain.Merchant;
import com.trustdeal.repo.MerchantRepository;
import com.trustdeal.trust.CompanyVerificationService;
import com.trustdeal.trust.TrustEngine;
import org.springframework.web.bind.annotation.*;

import java.util.Comparator;
import java.util.List;

@RestController
@RequestMapping("/api/merchants")
public class MerchantController {

    private final MerchantRepository merchantRepository;
    private final TrustEngine trustEngine;
    private final CompanyVerificationService verificationService;

    public MerchantController(MerchantRepository merchantRepository, TrustEngine trustEngine,
                              CompanyVerificationService verificationService) {
        this.merchantRepository = merchantRepository;
        this.trustEngine = trustEngine;
        this.verificationService = verificationService;
    }

    @GetMapping
    public List<MerchantTrustDto> list() {
        return merchantRepository.findAll().stream()
                .map(this::toDto)
                .sorted(Comparator.comparingDouble((MerchantTrustDto d) -> d.trust().score()).reversed())
                .toList();
    }

    @PostMapping("/{id}/verify")
    public MerchantTrustDto verify(@PathVariable Long id) {
        Merchant merchant = merchantRepository.findById(id).orElseThrow();
        CompanyVerificationService.CompanyMatch match = verificationService.findBestMatch(merchant.getName(), merchant.getDomain());
        if (match != null) {
            merchant.setLegalName(match.legalName());
            merchant.setSiren(match.siren());
            merchant.setVerified(true);
            if (merchant.getDescription() == null || merchant.getDescription().isBlank()) {
                merchant.setDescription("Entreprise vérifiée via Annuaire des Entreprises.");
            }
            merchant = merchantRepository.save(merchant);
        }
        return toDto(merchant);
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
