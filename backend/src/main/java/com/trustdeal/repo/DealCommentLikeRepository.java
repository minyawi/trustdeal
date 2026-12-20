package com.trustdeal.repo;

import com.trustdeal.domain.DealCommentLike;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface DealCommentLikeRepository extends JpaRepository<DealCommentLike, Long> {
    Optional<DealCommentLike> findByCommentIdAndUserId(Long commentId, String userId);
    long countByCommentId(Long commentId);

    interface LikeAgg {
        Long getCommentId();
        Long getLikes();
    }

    @Query("select l.comment.id as commentId, count(l) as likes from DealCommentLike l where l.comment.id in :ids group by l.comment.id")
    List<LikeAgg> aggregateByCommentIds(@Param("ids") List<Long> ids);

    @Query("select l.comment.id from DealCommentLike l where l.userId = :userId and l.comment.id in :ids")
    List<Long> likedCommentIds(@Param("userId") String userId, @Param("ids") List<Long> ids);
}
