package com.trustdeal.repo;

import com.trustdeal.domain.Offer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OfferRepository extends JpaRepository<Offer, Long> {

    List<Offer> findByProductId(Long productId);

    Optional<Offer> findFirstByProductIdAndMerchantId(Long productId, Long merchantId);

    List<Offer> findByProductIdInAndMerchantIdIn(Collection<Long> productIds, Collection<Long> merchantIds);

    List<Offer> findByFeaturedTrue();

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Offer o set o.featured = false where o.featured = true")
    int resetFeatured();
}
