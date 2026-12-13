package com.trustdeal.deals;

import com.trustdeal.domain.DealComment;
import com.trustdeal.domain.DealVote;
import com.trustdeal.domain.Offer;
import com.trustdeal.repo.DealCommentRepository;
import com.trustdeal.repo.DealVoteRepository;
import com.trustdeal.repo.OfferRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class DealCommunityService {

    private final DealVoteRepository voteRepository;
    private final DealCommentRepository commentRepository;
    private final OfferRepository offerRepository;

    public DealCommunityService(DealVoteRepository voteRepository,
                                DealCommentRepository commentRepository,
                                OfferRepository offerRepository) {
        this.voteRepository = voteRepository;
        this.commentRepository = commentRepository;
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
            // toggle off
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
        return commentRepository.findByOfferIdOrderByCreatedAtDesc(offerId).stream()
                .map(c -> new DealCommentDto(c.getId(), c.getAuthorName(), c.getContent(), c.getCreatedAt()))
                .toList();
    }

    @Transactional
    @CacheEvict(cacheNames = "dealDetail", key = "#offerId")
    public DealCommentDto addComment(Long offerId, String userId, String authorName, String content) {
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
        c = commentRepository.save(c);
        return new DealCommentDto(c.getId(), c.getAuthorName(), c.getContent(), c.getCreatedAt());
    }
}
