package com.trustdeal.deals;

import com.trustdeal.domain.DealComment;
import com.trustdeal.domain.DealCommentLike;
import com.trustdeal.domain.DealVote;
import com.trustdeal.domain.Offer;
import com.trustdeal.repo.DealCommentLikeRepository;
import com.trustdeal.repo.DealCommentRepository;
import com.trustdeal.repo.DealVoteRepository;
import com.trustdeal.repo.OfferRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
public class DealCommunityService {

    private final DealVoteRepository voteRepository;
    private final DealCommentRepository commentRepository;
    private final DealCommentLikeRepository likeRepository;
    private final OfferRepository offerRepository;

    public DealCommunityService(DealVoteRepository voteRepository,
                                DealCommentRepository commentRepository,
                                DealCommentLikeRepository likeRepository,
                                OfferRepository offerRepository) {
        this.voteRepository = voteRepository;
        this.commentRepository = commentRepository;
        this.likeRepository = likeRepository;
        this.offerRepository = offerRepository;
    }

    @Transactional(readOnly = true)
    public DealSocialDto getSocial(Long offerId, String userId) {
        int hot = voteRepository.countHotByOfferId(offerId);
        int cold = voteRepository.countColdByOfferId(offerId);
        long comments = commentRepository.countByOfferId(offerId);
        Integer myVote = voteRepository.findByOfferIdAndUserId(offerId, userId)
                .map(DealVote::getValue).orElse(null);
        return new DealSocialDto(hot - cold, hot, cold, comments, myVote);
    }

    @Transactional
    @CacheEvict(cacheNames = "dealDetail", key = "#offerId")
    public DealSocialDto vote(Long offerId, String userId, int value) {
        Offer offer = offerRepository.findById(offerId)
                .orElseThrow(() -> new IllegalArgumentException("Deal introuvable: " + offerId));
        int normalized = value >= 0 ? 1 : -1;
        DealVote vote = voteRepository.findByOfferIdAndUserId(offerId, userId).orElse(null);
        if (vote == null) {
            vote = new DealVote();
            vote.setOffer(offer);
            vote.setUserId(userId);
            vote.setValue(normalized);
            vote.setCreatedAt(LocalDateTime.now());
            vote.setUpdatedAt(LocalDateTime.now());
            voteRepository.save(vote);
        } else if (vote.getValue() == normalized) {
            voteRepository.delete(vote);
        } else {
            vote.setValue(normalized);
            vote.setUpdatedAt(LocalDateTime.now());
            voteRepository.save(vote);
        }
        return getSocial(offerId, userId);
    }

    @Transactional(readOnly = true)
    public List<DealCommentDto> getComments(Long offerId) {
        return getComments(offerId, "demo");
    }

    @Transactional(readOnly = true)
    public List<DealCommentDto> getComments(Long offerId, String userId) {
        List<DealComment> comments = commentRepository.findByOfferIdOrderByCreatedAtDesc(offerId);
        if (comments.isEmpty()) return List.of();
        List<Long> ids = comments.stream().map(DealComment::getId).toList();
        Map<Long, Long> likes = new HashMap<>();
        for (var agg : likeRepository.aggregateByCommentIds(ids)) likes.put(agg.getCommentId(), agg.getLikes());
        Set<Long> likedByMe = new HashSet<>(likeRepository.likedCommentIds(userId == null ? "demo" : userId, ids));
        return comments.stream().map(c -> new DealCommentDto(
                c.getId(),
                c.getParent() == null ? null : c.getParent().getId(),
                c.getAuthorName(),
                c.getContent(),
                c.getCreatedAt(),
                likes.getOrDefault(c.getId(), 0L),
                likedByMe.contains(c.getId())
        )).toList();
    }

    @Transactional
    @CacheEvict(cacheNames = "dealDetail", key = "#offerId")
    public DealCommentDto addComment(Long offerId, String userId, String authorName, String content, Long parentId) {
        Offer offer = offerRepository.findById(offerId)
                .orElseThrow(() -> new IllegalArgumentException("Deal introuvable: " + offerId));
        String clean = content == null ? "" : content.trim();
        if (clean.isBlank()) throw new IllegalArgumentException("Commentaire vide");
        if (clean.length() > 1000) clean = clean.substring(0, 1000);
        DealComment c = new DealComment();
        c.setOffer(offer);
        c.setUserId(userId == null || userId.isBlank() ? "demo" : userId);
        c.setAuthorName(authorName == null || authorName.isBlank() ? "Utilisateur" : authorName.trim());
        c.setContent(clean);
        c.setCreatedAt(LocalDateTime.now());
        if (parentId != null) {
            DealComment parent = commentRepository.findById(parentId)
                    .filter(p -> p.getOffer() != null && offerId.equals(p.getOffer().getId()))
                    .orElse(null);
            c.setParent(parent);
        }
        c = commentRepository.save(c);
        return new DealCommentDto(c.getId(), c.getParent() == null ? null : c.getParent().getId(),
                c.getAuthorName(), c.getContent(), c.getCreatedAt(), 0L, false);
    }

    @Transactional
    @CacheEvict(cacheNames = "dealDetail", key = "#offerId")
    public DealCommentDto toggleLike(Long offerId, Long commentId, String userId) {
        DealComment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new IllegalArgumentException("Commentaire introuvable: " + commentId));
        if (comment.getOffer() == null || !offerId.equals(comment.getOffer().getId())) {
            throw new IllegalArgumentException("Commentaire introuvable");
        }
        String uid = userId == null || userId.isBlank() ? "demo" : userId;
        DealCommentLike existing = likeRepository.findByCommentIdAndUserId(commentId, uid).orElse(null);
        if (existing == null) {
            DealCommentLike like = new DealCommentLike();
            like.setComment(comment);
            like.setUserId(uid);
            like.setCreatedAt(LocalDateTime.now());
            likeRepository.save(like);
        } else {
            likeRepository.delete(existing);
        }
        long likes = likeRepository.countByCommentId(commentId);
        boolean likedByMe = likeRepository.findByCommentIdAndUserId(commentId, uid).isPresent();
        return new DealCommentDto(comment.getId(), comment.getParent() == null ? null : comment.getParent().getId(),
                comment.getAuthorName(), comment.getContent(), comment.getCreatedAt(), likes, likedByMe);
    }
}
