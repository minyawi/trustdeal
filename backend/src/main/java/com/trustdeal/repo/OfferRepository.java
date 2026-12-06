package com.trustdeal.repo;

import com.trustdeal.domain.Offer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OfferRepository extends JpaRepository<Offer, Long> {

    List<Offer> findByProductId(Long productId);

    Optional<Offer> findFirstByProductIdAndMerchantId(Long productId, Long merchantId);
}
