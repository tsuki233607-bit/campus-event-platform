-- Activity information that students need in order to actually attend.
ALTER TABLE activity
    ADD COLUMN location VARCHAR(160) NOT NULL DEFAULT '' AFTER description,
    ADD COLUMN contact VARCHAR(160) NOT NULL DEFAULT '' AFTER location;

-- In-app notifications. dedupe_key is provided by scheduled reminders so a
-- restart or a repeated scan never creates the same reminder twice.
CREATE TABLE notification (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    type VARCHAR(32) NOT NULL,
    title VARCHAR(120) NOT NULL,
    body VARCHAR(500) NOT NULL,
    activity_id BIGINT NULL,
    dedupe_key VARCHAR(160) NULL,
    read_at DATETIME NULL,
    created_at DATETIME NOT NULL,
    CONSTRAINT fk_notification_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_notification_activity FOREIGN KEY (activity_id) REFERENCES activity(id) ON DELETE CASCADE,
    UNIQUE KEY uk_notification_user_dedupe (user_id, dedupe_key),
    INDEX idx_notification_user_read (user_id, read_at, created_at),
    INDEX idx_notification_activity (activity_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Give the existing fictional demo activities a location until an organizer edits them.
UPDATE activity SET location = CONCAT((SELECT name FROM campus WHERE campus.id = activity.campus_id), ' · 场地待确认')
WHERE location = '';
UPDATE activity SET contact = '活动主办方（校内咨询）'
WHERE contact = '';
