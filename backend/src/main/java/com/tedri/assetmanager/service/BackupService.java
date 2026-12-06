package com.tedri.assetmanager.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tedri.assetmanager.config.AppProperties;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

@Service
public class BackupService {
    private final AppProperties properties;
    private final ObjectMapper objectMapper;
    private final List<TableSnapshot> snapshots;

    public interface TableSnapshot {
        String name();
        List<?> rows();
    }

    public BackupService(AppProperties properties, ObjectMapper objectMapper, List<TableSnapshot> snapshots) {
        this.properties = properties;
        this.objectMapper = objectMapper;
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
