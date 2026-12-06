package com.trustdeal.repo;

import com.trustdeal.domain.AiUsage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Optional;

public interface AiUsageRepository extends JpaRepository<AiUsage, Long> {

    Optional<AiUsage> findByUserIdAndDay(String userId, LocalDate day);

    @Query("select coalesce(sum(u.estimatedCostMicros), 0) from AiUsage u "
            + "where u.day between :start and :end")
    long sumCostBetween(@Param("start") LocalDate start, @Param("end") LocalDate end);
}
