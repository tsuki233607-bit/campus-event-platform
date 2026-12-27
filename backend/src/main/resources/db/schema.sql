CREATE TABLE IF NOT EXISTS campus (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(32) NOT NULL UNIQUE,
    name VARCHAR(80) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS app_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    role VARCHAR(24) NOT NULL,
    campus_id BIGINT NOT NULL,
    grade TINYINT NULL,
    enabled TINYINT(1) NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL,
    CONSTRAINT fk_user_campus FOREIGN KEY (campus_id) REFERENCES campus(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS interest_tag (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(50) NOT NULL UNIQUE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS student_interest (
    student_id BIGINT NOT NULL,
    tag_id BIGINT NOT NULL,
    PRIMARY KEY (student_id, tag_id),
    CONSTRAINT fk_interest_student FOREIGN KEY (student_id) REFERENCES app_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_interest_tag FOREIGN KEY (tag_id) REFERENCES interest_tag(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS availability (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    student_id BIGINT NOT NULL,
    start_at DATETIME NOT NULL,
    end_at DATETIME NOT NULL,
    CONSTRAINT fk_availability_student FOREIGN KEY (student_id) REFERENCES app_user(id) ON DELETE CASCADE,
    INDEX idx_availability_student (student_id, start_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS activity (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    organizer_id BIGINT NOT NULL,
    campus_id BIGINT NOT NULL,
    title VARCHAR(120) NOT NULL,
    description TEXT NOT NULL,
    start_at DATETIME NOT NULL,
    end_at DATETIME NOT NULL,
    reg_start_at DATETIME NOT NULL,
    reg_end_at DATETIME NOT NULL,
    capacity INT NOT NULL,
    grade_min TINYINT NOT NULL,
    grade_max TINYINT NOT NULL,
    status VARCHAR(24) NOT NULL,
    reject_reason VARCHAR(500) NULL,
    reviewed_by BIGINT NULL,
    reviewed_at DATETIME NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT fk_activity_organizer FOREIGN KEY (organizer_id) REFERENCES app_user(id),
    CONSTRAINT fk_activity_campus FOREIGN KEY (campus_id) REFERENCES campus(id),
    CONSTRAINT fk_activity_reviewer FOREIGN KEY (reviewed_by) REFERENCES app_user(id),
    INDEX idx_activity_campus_status (campus_id, status),
    INDEX idx_activity_status_start (status, start_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS activity_tag (
    activity_id BIGINT NOT NULL,
    tag_id BIGINT NOT NULL,
    PRIMARY KEY (activity_id, tag_id),
    CONSTRAINT fk_activity_tag_activity FOREIGN KEY (activity_id) REFERENCES activity(id) ON DELETE CASCADE,
    CONSTRAINT fk_activity_tag_tag FOREIGN KEY (tag_id) REFERENCES interest_tag(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS activity_allowed_campus (
    activity_id BIGINT NOT NULL,
    campus_id BIGINT NOT NULL,
    PRIMARY KEY (activity_id, campus_id),
    CONSTRAINT fk_allowed_activity FOREIGN KEY (activity_id) REFERENCES activity(id) ON DELETE CASCADE,
    CONSTRAINT fk_allowed_campus FOREIGN KEY (campus_id) REFERENCES campus(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS activity_review (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    activity_id BIGINT NOT NULL,
    actor_id BIGINT NOT NULL,
    action VARCHAR(24) NOT NULL,
    reason VARCHAR(500) NULL,
    created_at DATETIME NOT NULL,
    CONSTRAINT fk_review_activity FOREIGN KEY (activity_id) REFERENCES activity(id) ON DELETE CASCADE,
    CONSTRAINT fk_review_actor FOREIGN KEY (actor_id) REFERENCES app_user(id),
    INDEX idx_review_activity (activity_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS participation (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    activity_id BIGINT NOT NULL,
    student_id BIGINT NOT NULL,
    status VARCHAR(24) NOT NULL,
    queue_ticket BIGINT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT fk_participation_activity FOREIGN KEY (activity_id) REFERENCES activity(id),
    CONSTRAINT fk_participation_student FOREIGN KEY (student_id) REFERENCES app_user(id),
    UNIQUE KEY uk_participation_activity_student (activity_id, student_id),
    INDEX idx_participation_queue (activity_id, status, queue_ticket),
    INDEX idx_participation_student (student_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS operation_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id CHAR(36) NOT NULL,
    activity_id BIGINT NOT NULL,
    operator_user_id BIGINT NOT NULL,
    subject_student_id BIGINT NOT NULL,
    action VARCHAR(32) NOT NULL,
    from_status VARCHAR(24) NULL,
    to_status VARCHAR(24) NOT NULL,
    reason_code VARCHAR(120) NULL,
    detail VARCHAR(1000) NULL,
    created_at DATETIME NOT NULL,
    CONSTRAINT fk_log_activity FOREIGN KEY (activity_id) REFERENCES activity(id),
    CONSTRAINT fk_log_operator FOREIGN KEY (operator_user_id) REFERENCES app_user(id),
    CONSTRAINT fk_log_student FOREIGN KEY (subject_student_id) REFERENCES app_user(id),
    INDEX idx_log_activity (activity_id, created_at),
    INDEX idx_log_student (subject_student_id, activity_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
