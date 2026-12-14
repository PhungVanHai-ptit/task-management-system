-- =============================================================
-- Add 2-level comment replies support (Flyway V3)
-- Tương thích MySQL 8 & H2 (MODE=MySQL)
-- =============================================================

ALTER TABLE comments ADD COLUMN parent_id BIGINT NULL;
ALTER TABLE comments ADD COLUMN reply_to_user_id BIGINT NULL;

CREATE INDEX idx_comments_issue_parent ON comments (issue_id, parent_id, created_at);
CREATE INDEX idx_comments_parent ON comments (parent_id);

ALTER TABLE comments
    ADD CONSTRAINT fk_comments_parent
        FOREIGN KEY (parent_id) REFERENCES comments (id) ON DELETE CASCADE;

ALTER TABLE comments
    ADD CONSTRAINT fk_comments_reply_to_user
        FOREIGN KEY (reply_to_user_id) REFERENCES users (id) ON DELETE SET NULL;
