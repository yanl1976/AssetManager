package com.tedri.assetmanager.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.util.LinkedHashMap;
import java.util.Map;

/** 幂等补齐旧库缺失列，避免 CREATE TABLE IF NOT EXISTS 不更新既有表结构。 */
@Component
public class SchemaMigrator implements ApplicationRunner {
    private final DataSource dataSource;
    private final JdbcTemplate jdbcTemplate;

    public SchemaMigrator(DataSource dataSource, JdbcTemplate jdbcTemplate) {
        this.dataSource = dataSource;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        Map<String, String[]> migrations = new LinkedHashMap<>();
        migrations.put("tool_exchange", new String[]{
                "old_asset_ids VARCHAR(512)",
                "new_item_ids VARCHAR(512)",
        });
        migrations.put("asset_transaction", new String[]{
                "from_dept VARCHAR(128)",
                "to_dept VARCHAR(128)",
        });
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            for (Map.Entry<String, String[]> entry : migrations.entrySet()) {
                String table = entry.getKey();
                for (String columnDef : entry.getValue()) {
                    String column = columnDef.split(" ")[0];
                    if (!columnExists(meta, table, column)) {
                        jdbcTemplate.execute("ALTER TABLE " + table + " ADD COLUMN " + columnDef);
                    }
                }
            }
        }
    }

    private boolean columnExists(DatabaseMetaData meta, String table, String column) throws Exception {
        try (ResultSet rs = meta.getColumns(null, null, table.toUpperCase(), column.toUpperCase())) {
            if (rs.next()) return true;
        }
        try (ResultSet rs = meta.getColumns(null, null, table, column)) {
            return rs.next();
        }
    }
}
