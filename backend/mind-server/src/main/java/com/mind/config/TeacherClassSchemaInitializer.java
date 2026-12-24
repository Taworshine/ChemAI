package com.mind.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 为已有团队数据库无感补充教师多班级及会议隔离所需结构。 */
@Component
public class TeacherClassSchemaInitializer implements ApplicationRunner {
    private final JdbcTemplate jdbcTemplate;

    public TeacherClassSchemaInitializer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS school_class (" +
                "id BIGINT PRIMARY KEY AUTO_INCREMENT, name VARCHAR(100) NOT NULL UNIQUE" +
                ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS teacher_class (" +
                "id BIGINT PRIMARY KEY AUTO_INCREMENT, teacher_id BIGINT NOT NULL, class_id BIGINT NOT NULL, " +
                "UNIQUE KEY uk_teacher_class (teacher_id, class_id), KEY idx_class_id (class_id)" +
                ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        addMeetingColumnIfMissing("meeting_type", "ALTER TABLE mobile_meeting ADD COLUMN meeting_type VARCHAR(20) NULL");
        addMeetingColumnIfMissing("class_id", "ALTER TABLE mobile_meeting ADD COLUMN class_id BIGINT NULL");
        jdbcTemplate.update("UPDATE mobile_meeting SET meeting_type = 'SUBJECT' WHERE meeting_type IS NULL OR meeting_type = ''");

        // 先吸收原有账号中的班级名称，再提供基础班级供新注册选择。
        jdbcTemplate.update("INSERT IGNORE INTO school_class(name) " +
                "SELECT DISTINCT TRIM(class_name) FROM sys_user WHERE class_name IS NOT NULL AND TRIM(class_name) <> ''");
        for (String name : new String[]{"高一（1）班", "高一（2）班", "高二（1）班", "高三（1）班"}) {
            jdbcTemplate.update("INSERT IGNORE INTO school_class(name) VALUES (?)", name);
        }
        jdbcTemplate.update("INSERT IGNORE INTO teacher_class(teacher_id, class_id) " +
                "SELECT u.id, c.id FROM sys_user u JOIN school_class c ON c.name COLLATE utf8mb4_unicode_ci = TRIM(u.class_name) COLLATE utf8mb4_unicode_ci " +
                "WHERE u.role = 'TEACHER' AND u.class_name IS NOT NULL AND TRIM(u.class_name) <> ''");
    }

    private void addMeetingColumnIfMissing(String column, String ddl) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.COLUMNS " +
                        "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'mobile_meeting' AND COLUMN_NAME = ?",
                Integer.class, column);
        if (count != null && count == 0) jdbcTemplate.execute(ddl);
    }
}
