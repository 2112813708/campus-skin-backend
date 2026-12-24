package com.gk.study.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

/**
 * 只执行一次的数据迁移，避免每次启动覆盖运营人员后续维护的数据。
 */
@Component
public class OneTimeDataMigration implements ApplicationRunner {

    private static final String PRODUCT_REFINEMENT_VERSION = "product-data-refinement-v1";
    private static final String DEMO_DATA_VERSION = "demo-data-v1";

    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;

    public OneTimeDataMigration(JdbcTemplate jdbcTemplate, DataSource dataSource) {
        this.jdbcTemplate = jdbcTemplate;
        this.dataSource = dataSource;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbcTemplate.execute(
                "create table if not exists b_data_migration (" +
                        "version varchar(64) not null primary key," +
                        "applied_time datetime not null default current_timestamp" +
                        ") engine=InnoDB default charset=utf8mb4");
        applyOnce(DEMO_DATA_VERSION, "data.sql");
        applyOnce(PRODUCT_REFINEMENT_VERSION, "product-data-refinement.sql");
    }

    private void applyOnce(String version, String script) {
        Integer applied = jdbcTemplate.queryForObject(
                "select count(*) from b_data_migration where version=?",
                Integer.class, version);
        if (applied != null && applied > 0) {
            return;
        }
        ResourceDatabasePopulator populator = new ResourceDatabasePopulator();
        populator.setSqlScriptEncoding("UTF-8");
        populator.setContinueOnError(false);
        populator.addScript(new ClassPathResource(script));
        populator.execute(dataSource);
        jdbcTemplate.update(
                "insert ignore into b_data_migration(version,applied_time) values(?,now())",
                version);
    }
}
