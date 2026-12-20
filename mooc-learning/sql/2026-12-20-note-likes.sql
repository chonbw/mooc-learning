-- MySQL 8: preserve existing note records and support repeated migration runs.
SET @mooc_note_likes_sql = IF(
    EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = 'mooc_learning'
          AND table_name = 'note'
          AND column_name = 'liked_times'
    ),
    'DO 0',
    'ALTER TABLE mooc_learning.note ADD COLUMN liked_times INT UNSIGNED NOT NULL DEFAULT 0'
);
PREPARE mooc_note_likes_stmt FROM @mooc_note_likes_sql;
EXECUTE mooc_note_likes_stmt;
DEALLOCATE PREPARE mooc_note_likes_stmt;
