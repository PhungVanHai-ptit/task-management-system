-- =============================================================
-- Add reply_to_comment_id for Discord-style quote & jump (Flyway V4)
-- Tương thích MySQL 8 & H2 (MODE=MySQL)
-- =============================================================

ALTER TABLE comments ADD COLUMN reply_to_comment_id BIGINT NULL;

CREATE INDEX idx_comments_reply_to_comment ON comments (reply_to_comment_id);

ALTER TABLE comments
    ADD CONSTRAINT fk_comments_reply_to_comment
        FOREIGN KEY (reply_to_comment_id) REFERENCES comments (id) ON DELETE SET NULL;

-- Backfill cho các reply cũ đã tạo từ V3 (trỏ về comment gốc)
UPDATE comments
SET reply_to_comment_id = parent_id
WHERE parent_id IS NOT NULL
  AND reply_to_comment_id IS NULL;
