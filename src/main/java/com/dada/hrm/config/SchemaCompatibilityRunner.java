package com.dada.hrm.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Order(0)
public class SchemaCompatibilityRunner implements CommandLineRunner {
    // CommandLineRunner runs automatically when the application starts.
    // Order(0) means this runs before SampleDataLoader.
    private final JdbcTemplate jdbcTemplate;

    public SchemaCompatibilityRunner(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(String... args) {
        try {
            // Keep old databases compatible if role column was created with a smaller type earlier.
            jdbcTemplate.execute("alter table app_users alter column role varchar(20)");
        } catch (RuntimeException ignored) {
            // The production database may already use a compatible varchar column.
        }
        addColumnIfMissing("technician_address", "varchar(255)");
        addColumnIfMissing("technician_city", "varchar(80)");
        addColumnIfMissing("technician_pincode", "varchar(20)");
        addColumnIfMissing("technician_skill_category", "varchar(120)");
        addColumnIfMissing("technician_experience_years", "int");
        addColumnIfMissing("technician_id_proof_type", "varchar(80)");
        addColumnIfMissing("technician_id_proof_number", "varchar(80)");
        addColumnIfMissing("technician_joining_date", "varchar(20)");
        addColumnIfMissing("technician_availability_status", "varchar(40)");
        addColumnIfMissing("technician_notes", "varchar(1000)");
    }

    private void addColumnIfMissing(String columnName, String columnType) {
        try {
            jdbcTemplate.execute("alter table app_users add column " + columnName + " " + columnType);
        } catch (RuntimeException ignored) {
            // Column already exists in upgraded databases.
        }
    }
}
