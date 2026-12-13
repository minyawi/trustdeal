package com.trustdeal.repo;

import com.trustdeal.domain.DealComment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DealCommentRepository extends JpaRepository<DealComment, Long> {
    List<DealComment> findByOfferIdOrderByCreatedAtDesc(Long offerId);
    long countByOfferId(Long offerId);
}
