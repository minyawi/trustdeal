package com.trustdeal.repo;

import com.trustdeal.domain.PricePoint;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PricePointRepository extends JpaRepository<PricePoint, Long> {

    List<PricePoint> findByProductIdAndDateAfter(Long productId, LocalDate date);

    List<PricePoint> findByProductIdAndMerchantIdAndDateAfter(Long productId, Long merchantId, LocalDate date);

    List<PricePoint> findByProductIdOrderByDateAsc(Long productId);

    Optional<PricePoint> findFirstByProductIdAndMerchantIdAndDate(Long productId,
                                                                  Long merchantId,
                                                                  LocalDate date);

    long countByProductIdAndMerchantIdAndDate(Long productId, Long merchantId, LocalDate date);

    List<PricePoint> findByDateAndProductIdInAndMerchantIdIn(LocalDate date,
                                                             Collection<Long> productIds,
                                                             Collection<Long> merchantIds);
}
