package com.mind.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 为已有数据库无感补充注册审核字段，历史账号保持可登录。 */
@Component
public class UserApprovalSchemaInitializer implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    public UserApprovalSchemaInitializer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        addColumnIfMissing("approval_status", "ALTER TABLE sys_user ADD COLUMN approval_status VARCHAR(20) NULL");
        addColumnIfMissing("reject_reason", "ALTER TABLE sys_user ADD COLUMN reject_reason VARCHAR(500) NULL");
        jdbcTemplate.update("UPDATE sys_user SET approval_status = 'APPROVED' WHERE approval_status IS NULL OR approval_status = ''");
    }

    private void addColumnIfMissing(String column, String ddl) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.COLUMNS " +
                        "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = ?",
                Integer.class, column);
        if (count != null && count == 0) jdbcTemplate.execute(ddl);
    }
}
