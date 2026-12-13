package com.trustdeal.repo;

import com.trustdeal.domain.DealVote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface DealVoteRepository extends JpaRepository<DealVote, Long> {
    Optional<DealVote> findByOfferIdAndUserId(Long offerId, String userId);

    @Query("select coalesce(sum(v.value), 0) from DealVote v where v.offer.id = :offerId")
    int sumByOfferId(@Param("offerId") Long offerId);

    @Query("select count(v) from DealVote v where v.offer.id = :offerId and v.value = 1")
    int countHotByOfferId(@Param("offerId") Long offerId);

    @Query("select count(v) from DealVote v where v.offer.id = :offerId and v.value = -1")
    int countColdByOfferId(@Param("offerId") Long offerId);

    interface VoteAgg {
        Long getOfferId();
        Integer getScore();
    }

    @Query("select v.offer.id as offerId, coalesce(sum(v.value),0) as score from DealVote v where v.offer.id in :ids group by v.offer.id")
    List<VoteAgg> aggregateByOfferIds(@Param("ids") List<Long> ids);
}
