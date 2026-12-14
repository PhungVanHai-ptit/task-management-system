-- =============================================================
-- Mini Jira – Initial Database Schema (Flyway V1)
-- Tương thích MySQL 8 & H2 (MODE=MySQL)
-- =============================================================

-- 1. roles (hệ thống — Spring Security)
CREATE TABLE IF NOT EXISTS roles (
    id   BIGINT      NOT NULL AUTO_INCREMENT,
    name VARCHAR(50) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_roles_name (name)
);

-- 2. users
CREATE TABLE IF NOT EXISTS users (
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    email              VARCHAR(150) NOT NULL,
    password_hash      VARCHAR(255) NOT NULL,
    full_name          VARCHAR(100) NOT NULL,
    avatar_url         VARCHAR(512) NULL,
    is_locked          BOOLEAN      NOT NULL DEFAULT FALSE,
    email_verified     BOOLEAN      NOT NULL DEFAULT FALSE,
    mute_task_emails   BOOLEAN      NOT NULL DEFAULT FALSE,
    token_version      INT          NOT NULL DEFAULT 1,
    role_id            BIGINT       NOT NULL,
    deleted_at         DATETIME     NULL,
    created_at         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_users_email (email),
    INDEX idx_users_email (email),
    CONSTRAINT fk_users_role FOREIGN KEY (role_id) REFERENCES roles(id) ON DELETE RESTRICT
);

-- 3. project_roles (role trong ngữ cảnh project)
CREATE TABLE IF NOT EXISTS project_roles (
    id   BIGINT      NOT NULL AUTO_INCREMENT,
    name VARCHAR(50) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_project_roles_name (name)
);

-- 4. projects
CREATE TABLE IF NOT EXISTS projects (
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    `key`              VARCHAR(20)  NOT NULL,
    name               VARCHAR(150) NOT NULL,
    description        TEXT         NULL,
    cover_image_url    VARCHAR(512) NULL,
    creator_id         BIGINT       NULL,
    self_assign_policy VARCHAR(30)  NOT NULL DEFAULT 'UNASSIGNED_ONLY',
    created_at         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_projects_key (`key`),
    CONSTRAINT fk_projects_creator FOREIGN KEY (creator_id) REFERENCES users(id) ON DELETE SET NULL
);

-- 5. project_members
CREATE TABLE IF NOT EXISTS project_members (
    project_id      BIGINT NOT NULL,
    user_id         BIGINT NOT NULL,
    project_role_id BIGINT NOT NULL,
    PRIMARY KEY (project_id, user_id),
    CONSTRAINT fk_pm_project      FOREIGN KEY (project_id)      REFERENCES projects(id)      ON DELETE CASCADE,
    CONSTRAINT fk_pm_user         FOREIGN KEY (user_id)         REFERENCES users(id)         ON DELETE CASCADE,
    CONSTRAINT fk_pm_project_role FOREIGN KEY (project_role_id) REFERENCES project_roles(id) ON DELETE RESTRICT
);

-- 6. labels
CREATE TABLE IF NOT EXISTS labels (
    id   BIGINT      NOT NULL AUTO_INCREMENT,
    name VARCHAR(50) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_labels_name (name)
);

-- 7. issues
CREATE TABLE IF NOT EXISTS issues (
    id                      BIGINT       NOT NULL AUTO_INCREMENT,
    issue_key               VARCHAR(20)  NOT NULL,
    project_id              BIGINT       NOT NULL,
    reporter_id             BIGINT       NOT NULL,
    assignee_id             BIGINT       NULL,
    title                   VARCHAR(200) NOT NULL,
    description             TEXT         NULL,
    status                  VARCHAR(20)  NOT NULL DEFAULT 'TODO',
    priority                VARCHAR(10)  NOT NULL DEFAULT 'MEDIUM',
    due_date                DATETIME     NULL,
    version                 BIGINT       NOT NULL DEFAULT 0,
    is_public               BOOLEAN      NOT NULL DEFAULT FALSE,
    time_todo_to_progress   BIGINT       NULL,
    time_progress_to_review BIGINT       NULL,
    time_review_to_done     BIGINT       NULL,
    time_done_to_review     BIGINT       NULL,
    time_review_to_progress BIGINT       NULL,
    time_progress_to_todo   BIGINT       NULL,
    created_at              DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_issues_key (issue_key),
    INDEX idx_issues_status     (status),
    INDEX idx_issues_due_date   (due_date),
    INDEX idx_issues_assignee   (assignee_id),
    INDEX idx_issues_status_due (status, due_date),
    CONSTRAINT fk_issues_project  FOREIGN KEY (project_id)  REFERENCES projects(id) ON DELETE CASCADE,
    CONSTRAINT fk_issues_reporter FOREIGN KEY (reporter_id) REFERENCES users(id)    ON DELETE RESTRICT,
    CONSTRAINT fk_issues_assignee FOREIGN KEY (assignee_id) REFERENCES users(id)    ON DELETE SET NULL
);

-- 8. issue_labels
CREATE TABLE IF NOT EXISTS issue_labels (
    issue_id BIGINT NOT NULL,
    label_id BIGINT NOT NULL,
    PRIMARY KEY (issue_id, label_id),
    CONSTRAINT fk_il_issue FOREIGN KEY (issue_id) REFERENCES issues(id) ON DELETE CASCADE,
    CONSTRAINT fk_il_label FOREIGN KEY (label_id) REFERENCES labels(id) ON DELETE CASCADE
);

-- 9. comments
CREATE TABLE IF NOT EXISTS comments (
    id         BIGINT   NOT NULL AUTO_INCREMENT,
    issue_id   BIGINT   NOT NULL,
    author_id  BIGINT   NOT NULL,
    content    TEXT     NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    INDEX idx_comments_issue (issue_id),
    CONSTRAINT fk_comments_issue  FOREIGN KEY (issue_id)  REFERENCES issues(id) ON DELETE CASCADE,
    CONSTRAINT fk_comments_author FOREIGN KEY (author_id) REFERENCES users(id)  ON DELETE RESTRICT
);

-- 10. notifications
CREATE TABLE IF NOT EXISTS notifications (
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    user_id         BIGINT      NOT NULL,
    issue_id        BIGINT      NOT NULL,
    type            VARCHAR(30) NOT NULL,
    channel         VARCHAR(20) NOT NULL DEFAULT 'EMAIL',
    sent_at         DATETIME    NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at      DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    retry_count     INT         NOT NULL DEFAULT 0,
    last_attempt_at DATETIME    NULL,
    PRIMARY KEY (id),
    INDEX idx_notif_user  (user_id),
    INDEX idx_notif_retry (status, channel, created_at, retry_count),
    CONSTRAINT fk_notif_user  FOREIGN KEY (user_id)  REFERENCES users(id)  ON DELETE CASCADE,
    CONSTRAINT fk_notif_issue FOREIGN KEY (issue_id) REFERENCES issues(id) ON DELETE CASCADE
);

-- 11. verification_tokens
CREATE TABLE IF NOT EXISTS verification_tokens (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    user_id     BIGINT      NOT NULL,
    token       VARCHAR(36) NOT NULL,
    expiry_date DATETIME    NOT NULL,
    created_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_vt_token (token),
    INDEX idx_vt_user   (user_id),
    INDEX idx_vt_expiry (expiry_date),
    CONSTRAINT fk_vt_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- 12. password_reset_tokens
CREATE TABLE IF NOT EXISTS password_reset_tokens (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    user_id     BIGINT      NOT NULL,
    token       VARCHAR(36) NOT NULL,
    expiry_date DATETIME    NOT NULL,
    created_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_prt_token (token),
    INDEX idx_prt_user   (user_id),
    INDEX idx_prt_expiry (expiry_date),
    CONSTRAINT fk_prt_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- 13. refresh_tokens
CREATE TABLE IF NOT EXISTS refresh_tokens (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    token_hash  VARCHAR(64)  NOT NULL,
    user_id     BIGINT       NOT NULL,
    device_info VARCHAR(255) NULL,
    expires_at  DATETIME     NOT NULL,
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_rt_token_hash (token_hash),
    INDEX idx_rt_user    (user_id),
    INDEX idx_rt_expires (expires_at),
    CONSTRAINT fk_rt_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- 14. blacklisted_tokens
CREATE TABLE IF NOT EXISTS blacklisted_tokens (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    jti        VARCHAR(36) NOT NULL,
    expires_at DATETIME    NOT NULL,
    created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_bt_jti (jti),
    INDEX idx_blacklisted_tokens_expires_at (expires_at)
);

-- 15. images (Polymorphic association: ISSUE | COMMENT | USER | PROJECT)
CREATE TABLE IF NOT EXISTS images (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    entity_type VARCHAR(20)  NOT NULL,
    entity_id   BIGINT       NOT NULL,
    file_name   VARCHAR(255) NOT NULL,
    stored_name VARCHAR(255) NOT NULL,
    url         VARCHAR(512) NOT NULL,
    file_size   BIGINT       NULL,
    mime_type   VARCHAR(100) NULL,
    uploaded_by BIGINT       NOT NULL,
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_images_stored_name (stored_name),
    INDEX idx_images_entity (entity_type, entity_id),
    CONSTRAINT fk_images_uploaded_by FOREIGN KEY (uploaded_by) REFERENCES users(id) ON DELETE RESTRICT
);

-- 16. issue_change_logs
CREATE TABLE IF NOT EXISTS issue_change_logs (
    id                      BIGINT        NOT NULL AUTO_INCREMENT,
    issue_id                BIGINT        NOT NULL,
    changed_by              BIGINT        NULL,
    field_name              VARCHAR(50)   NOT NULL DEFAULT 'STATUS',
    old_value               VARCHAR(1000) NULL,
    new_value               VARCHAR(1000) NULL,
    transition_time_minutes BIGINT        NULL,
    changed_at              DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    INDEX idx_icl_issue_field   (issue_id, field_name),
    INDEX idx_icl_issue_changed (issue_id, changed_at),
    CONSTRAINT fk_icl_issue FOREIGN KEY (issue_id)   REFERENCES issues(id) ON DELETE CASCADE,
    CONSTRAINT fk_icl_user  FOREIGN KEY (changed_by) REFERENCES users(id)  ON DELETE SET NULL
);

-- =============================================================
-- Seed data mặc định
-- =============================================================
INSERT IGNORE INTO roles (name) VALUES ('ADMIN'), ('USER');

INSERT IGNORE INTO project_roles (name)
VALUES ('PROJECT_MANAGER'), ('DEVELOPER'), ('REPORTER'), ('TESTER'), ('BA');

INSERT IGNORE INTO labels (name)
VALUES ('bug'), ('feature'), ('improvement'), ('documentation'), ('hotfix');
