package com.tedri.assetmanager.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tedri.assetmanager.common.BusinessException;
import com.tedri.assetmanager.common.ErrorCode;
import com.tedri.assetmanager.config.AppProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

@Service
public class BackupService {
    private static final Set<String> RESTORABLE_TABLES = Set.of(
            "organization", "asset_category", "supplier", "asset_status", "person", "asset",
            "asset_transaction", "asset_repair", "scrap_application", "tool_exchange",
            "stock_category", "stock_item", "stock_record", "depreciation_record",
            "asset_code_rule", "sys_user", "sys_role", "system_log", "system_config", "system_setting");

    private final AppProperties properties;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbcTemplate;
    private final List<TableSnapshot> snapshots;

    public interface TableSnapshot {
        String name();
        List<?> rows();
    }

    public BackupService(AppProperties properties, ObjectMapper objectMapper, JdbcTemplate jdbcTemplate,
                         List<TableSnapshot> snapshots) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.jdbcTemplate = jdbcTemplate;
        this.snapshots = snapshots;
    }

    public Map<String, Object> create() throws IOException {
        Path dir = Path.of(properties.getBackupDir());
        Files.createDirectories(dir);
        String fileName = "asset_backup_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")) + ".json";
        Path target = dir.resolve(fileName);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("version", properties.getVersion());
        payload.put("createdAt", LocalDateTime.now().toString());
        int total = 0;
        for (TableSnapshot snapshot : snapshots) {
            List<?> rows = snapshot.rows();
            payload.put(snapshot.name(), rows);
            total += rows.size();
        }
        payload.put("totalRows", total);
        objectMapper.writerWithDefaultPrettyPrinter().writeValue(target.toFile(), payload);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("fileName", fileName);
        result.put("hostPath", displayPath(target));
        result.put("sizeBytes", Files.size(target));
        result.put("totalRows", total);
        result.put("tableCount", snapshots.size());
        return result;
    }

    public byte[] download(String fileName) throws IOException {
        return Files.readAllBytes(resolveFile(fileName));
    }

    public void delete(String fileName) throws IOException {
        Files.deleteIfExists(resolveFile(fileName));
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> restore(String fileName) throws IOException {
        JsonNode root = objectMapper.readTree(resolveFile(fileName).toFile());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("fileName", fileName);
        int restoredTables = 0;
        int restoredRows = 0;
        for (String table : RESTORABLE_TABLES) {
            JsonNode rows = root.get(table);
            if (rows == null || !rows.isArray()) continue;
            List<String> columns = new ArrayList<>();
            Iterator<String> names = rows.size() > 0 ? rows.get(0).fieldNames() : java.util.Collections.emptyIterator();
            while (names.hasNext()) columns.add(names.next());
            jdbcTemplate.update("DELETE FROM " + table);
            if (!columns.isEmpty() && rows.size() > 0) {
                String placeholders = String.join(",", java.util.Collections.nCopies(columns.size(), "?"));
                List<String> dbColumns = columns.stream().map(BackupService::dbColumn).toList();
                String sql = "INSERT INTO " + table + " (" + String.join(",", dbColumns) + ") VALUES (" + placeholders + ")";
                for (JsonNode row : rows) {
                    Object[] values = new Object[columns.size()];
                    for (int i = 0; i < columns.size(); i++) {
                        JsonNode value = row.get(columns.get(i));
                        values[i] = value == null || value.isNull() ? null : value.asText();
                    }
                    jdbcTemplate.update(sql, values);
                }
            }
            restoredTables++;
            restoredRows += rows.size();
        }
        if (restoredTables == 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "备份文件不含可恢复数据");
        }
        result.put("restoredTables", restoredTables);
        result.put("restoredRows", restoredRows);
        return result;
    }

    private static String dbColumn(String name) {
        return name.replaceAll("([A-Z])", "_$1").toLowerCase();
    }

    private Path resolveFile(String fileName) {
        if (fileName == null || fileName.isBlank() || fileName.contains("/") || fileName.contains("\\")
                || fileName.contains("..")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "非法备份文件名");
        }
        Path dir = Path.of(properties.getBackupDir()).toAbsolutePath().normalize();
        Path file = dir.resolve(fileName).normalize();
        if (!file.startsWith(dir)) throw new BusinessException(ErrorCode.BAD_REQUEST, "非法备份文件名");
        if (!Files.exists(file)) throw new BusinessException(ErrorCode.NOT_FOUND, "备份文件不存在");
        return file;
    }

    private String displayPath(Path file) {
        String hostDir = properties.getBackupHostDir();
        if (hostDir == null || hostDir.isBlank()) return file.toAbsolutePath().toString();
        return Path.of(hostDir, file.getFileName().toString()).toAbsolutePath().toString();
    }

    public List<Map<String, Object>> list() throws IOException {
        Path dir = Path.of(properties.getBackupDir());
        if (!Files.exists(dir)) return List.of();
        List<Map<String, Object>> items = new ArrayList<>();
        try (Stream<Path> stream = Files.list(dir)) {
            stream.filter(p -> p.getFileName().toString().endsWith(".json"))
                    .sorted((a, b) -> b.getFileName().toString().compareTo(a.getFileName().toString()))
                    .forEach(p -> {
                        try {
                            Map<String, Object> item = new LinkedHashMap<>();
                            item.put("fileName", p.getFileName().toString());
                            item.put("hostPath", displayPath(p));
                            item.put("sizeBytes", Files.size(p));
                            item.put("createdAt", Files.getLastModifiedTime(p).toString());
                            items.add(item);
                        } catch (IOException ex) {
                            throw new IllegalStateException("cannot read backup file", ex);
                        }
                    });
        }
        return items;
    }
}
