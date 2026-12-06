package com.tedri.assetmanager.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tedri.assetmanager.common.BusinessException;
import com.tedri.assetmanager.common.CrudController;
import com.tedri.assetmanager.common.ErrorCode;
import com.tedri.assetmanager.common.Result;
import com.tedri.assetmanager.entity.Person;
import com.tedri.assetmanager.mapper.PersonMapper;
import com.tedri.assetmanager.security.LoginUser;
import com.tedri.assetmanager.security.SecurityUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/persons")
public class PersonController extends CrudController<Person> {
    private final PersonMapper mapper;

    public PersonController(PersonMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    protected BaseMapper<Person> mapper() {
        return mapper;
    }

    @Override
    protected QueryWrapper<Person> queryWrapper() {
        QueryWrapper<Person> wrapper = new QueryWrapper<>();
        LoginUser user = SecurityUtils.currentUser();
        if (user != null && !SecurityUtils.isAdmin() && !user.getOrgIds().isEmpty()) {
            wrapper.in("org_id", user.getOrgIds());
        }
        wrapper.orderByAsc("id");
        return wrapper;
    }

    @GetMapping("/export")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_basic_edit')")
    public ResponseEntity<byte[]> export() {
        StringBuilder csv = new StringBuilder("\uFEFF工号,姓名,部门,岗位,电话,邮箱,状态,组织ID\n");
        for (Person person : mapper.selectList(queryWrapper())) {
            csv.append(cell(person.getJobNumber())).append(',')
                    .append(cell(person.getName())).append(',')
                    .append(cell(person.getDept())).append(',')
                    .append(cell(person.getPosition())).append(',')
                    .append(cell(person.getPhone())).append(',')
                    .append(cell(person.getEmail())).append(',')
                    .append(cell(person.getStatus())).append(',')
                    .append(cell(person.getOrgId())).append('\n');
        }
        return ResponseEntity.ok()
                .contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=persons.csv")
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping("/import")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('PERM_basic_edit')")
    @Transactional(rollbackFor = Exception.class)
    public Result<Map<String, Object>> importCsv(@RequestParam("file") MultipartFile file) throws IOException {
        String content = new String(file.getBytes(), StandardCharsets.UTF_8).replaceFirst("^\uFEFF", "");
        List<String[]> rows = parseCsv(content);
        if (rows.isEmpty()) throw new BusinessException(ErrorCode.BAD_REQUEST, "CSV 为空");
        Map<String, Integer> headers = new LinkedHashMap<>();
        for (int i = 0; i < rows.get(0).length; i++) headers.put(rows.get(0)[i].trim(), i);
        int imported = 0;
        int skipped = 0;
        for (int r = 1; r < rows.size(); r++) {
            String[] row = rows.get(r);
            if (row.length == 1 && row[0].isBlank()) continue;
            Person person = new Person();
            person.setJobNumber(value(row, headers, "工号", "jobNumber"));
            person.setName(value(row, headers, "姓名", "name"));
            person.setDept(value(row, headers, "部门", "dept"));
            person.setPosition(value(row, headers, "岗位", "position"));
            person.setPhone(value(row, headers, "电话", "phone"));
            person.setEmail(value(row, headers, "邮箱", "email"));
            String status = value(row, headers, "状态", "status");
            person.setStatus(status.isBlank() ? "active" : status);
            String org = value(row, headers, "组织ID", "orgId");
            if (!org.isBlank()) person.setOrgId(Long.valueOf(org));
            if (!allowedOrg(person.getOrgId())) {
                skipped++;
                continue;
            }
            Person existing = person.getJobNumber() == null || person.getJobNumber().isBlank() ? null
                    : mapper.selectOne(new LambdaQueryWrapper<Person>().eq(Person::getJobNumber, person.getJobNumber()).last("LIMIT 1"));
            if (existing == null) mapper.insert(person);
            else {
                person.setId(existing.getId());
                mapper.updateById(person);
            }
            imported++;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("imported", imported);
        result.put("skipped", skipped);
        return Result.ok(result);
    }

    private boolean allowedOrg(Long orgId) {
        LoginUser user = SecurityUtils.currentUser();
        return SecurityUtils.isAdmin() || orgId == null || user == null
                || user.getOrgIds().isEmpty() || user.getOrgIds().contains(orgId);
    }

    private static String value(String[] row, Map<String, Integer> headers, String zh, String en) {
        Integer index = headers.containsKey(zh) ? headers.get(zh) : headers.get(en);
        if (index == null || index >= row.length) return "";
        return row[index].trim().replaceAll("^\"|\"$", "");
    }

    private static String cell(Object value) {
        if (value == null) return "";
        String text = String.valueOf(value);
        return text.contains(",") || text.contains("\"") ? "\"" + text.replace("\"", "\"\"") + "\"" : text;
    }

    private static List<String[]> parseCsv(String content) {
        List<String[]> rows = new ArrayList<>();
        for (String line : content.split("\\r?\\n")) {
            if (line.isBlank()) continue;
            List<String> cells = new ArrayList<>();
            boolean quoted = false;
            StringBuilder cell = new StringBuilder();
            for (int i = 0; i < line.length(); i++) {
                char ch = line.charAt(i);
                if (ch == '"') {
                    if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else quoted = !quoted;
                } else if (ch == ',' && !quoted) {
                    cells.add(cell.toString());
                    cell.setLength(0);
                } else cell.append(ch);
            }
            cells.add(cell.toString());
            rows.add(cells.toArray(new String[0]));
        }
        return rows;
    }
}
