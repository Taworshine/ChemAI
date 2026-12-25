-- 为移动端“教案”增加独立类型，保留现有文档数据和其他类型。
-- 执行前请备份数据库；执行后可运行 SHOW COLUMNS FROM edu_document LIKE 'doc_type'; 验证。
ALTER TABLE edu_document
    MODIFY COLUMN doc_type ENUM('COURSEWARE', 'LESSON_PLAN', 'EXAM', 'ERROR_BOOK') NOT NULL;
