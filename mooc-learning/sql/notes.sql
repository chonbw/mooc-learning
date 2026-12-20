CREATE TABLE IF NOT EXISTS note (
 id BIGINT NOT NULL PRIMARY KEY,
 user_id BIGINT NOT NULL,
 course_id BIGINT NOT NULL,
 chapter_id BIGINT NOT NULL,
 section_id BIGINT NOT NULL,
 note_moment INT NOT NULL DEFAULT 0,
 content TEXT NOT NULL,
 is_private BIT(1) NOT NULL DEFAULT b'0',
 hidden BIT(1) NOT NULL DEFAULT b'0',
 hidden_reason VARCHAR(512) DEFAULT NULL,
 author_id BIGINT NOT NULL,
 gathered_note_id BIGINT DEFAULT NULL,
 is_gathered BIT(1) NOT NULL DEFAULT b'0',
 create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
 UNIQUE KEY uk_collector (user_id, gathered_note_id),
 KEY idx_course (course_id, hidden, is_gathered),
 KEY idx_section (section_id, note_moment),
 KEY idx_gathered (gathered_note_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS note_user (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 note_id BIGINT NOT NULL,
 user_id BIGINT NOT NULL,
 is_gathered BIT(1) NOT NULL DEFAULT b'0',
 create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 UNIQUE KEY uk_note_user (note_id,user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
