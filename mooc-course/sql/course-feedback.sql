-- Run against the course-service database (mooc_course for local Docker).
-- Additive and safe to rerun; leaves all existing course rows untouched.
CREATE TABLE IF NOT EXISTS course_favorite (
    user_id BIGINT NOT NULL,
    course_id BIGINT NOT NULL,
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (user_id, course_id),
    KEY idx_course_favorite_user_time (user_id, create_time, course_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS course_review (
    user_id BIGINT NOT NULL,
    course_id BIGINT NOT NULL,
    score TINYINT UNSIGNED NOT NULL,
    content VARCHAR(500) NOT NULL,
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (user_id, course_id),
    KEY idx_course_review_course_time (course_id, create_time, user_id),
    CONSTRAINT chk_course_review_score CHECK (score BETWEEN 1 AND 5)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
