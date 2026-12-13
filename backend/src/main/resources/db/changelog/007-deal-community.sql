--liquibase formatted sql

--changeset trustdeal:007-deal-votes
CREATE TABLE deal_vote (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    offer_id BIGINT NOT NULL REFERENCES offer(id) ON DELETE CASCADE,
    user_id VARCHAR(120) NOT NULL DEFAULT 'demo',
    value INT NOT NULL, -- +1 hot, -1 cold
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_deal_vote_offer_user UNIQUE (offer_id, user_id)
);
CREATE INDEX idx_deal_vote_offer ON deal_vote(offer_id);

--changeset trustdeal:007-deal-comments
CREATE TABLE deal_comment (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    offer_id BIGINT NOT NULL REFERENCES offer(id) ON DELETE CASCADE,
    user_id VARCHAR(120) NOT NULL DEFAULT 'demo',
    author_name VARCHAR(120) NOT NULL DEFAULT 'Utilisateur',
    content VARCHAR(1000) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_deal_comment_offer_created ON deal_comment(offer_id, created_at DESC);
