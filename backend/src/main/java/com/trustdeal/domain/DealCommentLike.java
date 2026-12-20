package com.trustdeal.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "deal_comment_like")
@Getter
@Setter
@NoArgsConstructor
public class DealCommentLike {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "comment_id")
    private DealComment comment;

    @Column(name = "user_id")
    private String userId = "demo";

    @Column(name = "created_at")
    private LocalDateTime createdAt = LocalDateTime.now();
}
