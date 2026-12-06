package com.tedri.assetmanager.controller;

import com.tedri.assetmanager.common.BusinessException;
import com.tedri.assetmanager.common.ErrorCode;
import com.tedri.assetmanager.common.Result;
import com.tedri.assetmanager.config.AppProperties;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/files")
public class FileController {
    private static final long MAX_BYTES = 16L * 1024 * 1024;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "jpg", "jpeg", "png", "gif", "pdf", "doc", "docx", "xls", "xlsx", "zip");

    private final AppProperties properties;

    public FileController(AppProperties properties) {
        this.properties = properties;
    }

    @PostMapping("/upload")
    public Result<Map<String, Object>> upload(@RequestParam("file") MultipartFile file) throws IOException {
        if (file.isEmpty()) throw new BusinessException(ErrorCode.BAD_REQUEST, "文件为空");
        if (file.getSize() > MAX_BYTES) throw new BusinessException(ErrorCode.BAD_REQUEST, "文件超过 16MB");
        String original = file.getOriginalFilename() == null ? "file" : file.getOriginalFilename();
        String extension = original.contains(".") ? original.substring(original.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : "";
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持的文件类型：" + extension);
        }
        String safeName = UUID.randomUUID().toString().replace("-", "") + "_"
                + original.replaceAll("[^\\p{L}\\p{N}._-]", "_");
        Path directory = Path.of(properties.getUploadDir(), LocalDate.now().toString());
        Files.createDirectories(directory);
        Path target = directory.resolve(safeName);
        file.transferTo(target.toAbsolutePath());

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("fileName", safeName);
        data.put("originalName", original);
        String hostDir = properties.getUploadHostDir();
        data.put("hostPath", hostDir == null || hostDir.isBlank()
                ? target.toAbsolutePath().toString()
                : Path.of(hostDir, LocalDate.now().toString(), safeName).toAbsolutePath().toString());
        data.put("sizeBytes", Files.size(target));
        return Result.ok(data);
    }
}
