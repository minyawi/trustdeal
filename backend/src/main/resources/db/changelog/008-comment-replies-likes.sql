--liquibase formatted sql

--changeset trustdeal:008-comment-replies
ALTER TABLE deal_comment ADD COLUMN IF NOT EXISTS parent_id BIGINT NULL REFERENCES deal_comment(id) ON DELETE CASCADE;
CREATE INDEX IF NOT EXISTS idx_deal_comment_parent ON deal_comment(parent_id);

--changeset trustdeal:008-comment-likes
CREATE TABLE IF NOT EXISTS deal_comment_like (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    comment_id BIGINT NOT NULL REFERENCES deal_comment(id) ON DELETE CASCADE,
    user_id VARCHAR(120) NOT NULL DEFAULT 'demo',
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_deal_comment_like UNIQUE (comment_id, user_id)
);
CREATE INDEX IF NOT EXISTS idx_deal_comment_like_comment ON deal_comment_like(comment_id);
