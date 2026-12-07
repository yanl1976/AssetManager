package com.tedri.assetmanager.yunzhijia;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tedri.assetmanager.entity.Organization;
import com.tedri.assetmanager.entity.Person;
import com.tedri.assetmanager.mapper.OrganizationMapper;
import com.tedri.assetmanager.mapper.PersonMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 云之家通讯录同步：只做增量 upsert，不删除组织/人员；离职人员置 inactive 保留资产关联。 */
@Slf4j
@Service
public class YzjSyncService {
    private final YzjContactClient client;
    private final OrganizationMapper organizationMapper;
    private final PersonMapper personMapper;
    private final ObjectMapper mapper = new ObjectMapper();

    public YzjSyncService(YzjContactClient client, OrganizationMapper organizationMapper, PersonMapper personMapper) {
        this.client = client;
        this.organizationMapper = organizationMapper;
        this.personMapper = personMapper;
    }

    public Map<String, Object> sync() {
        long start = System.currentTimeMillis();
        Map<String, Object> stats = new LinkedHashMap<>();
        List<Map<String, Object>> deptRows = client.fetchAllDepartments();
        List<Map<String, Object>> personRows = client.fetchAllPersons();

        Map<Long, Organization> orgsById = loadOrganizations();
        Map<String, Long> orgIdByYzj = new LinkedHashMap<>();
        int deptsCreated = 0;
        int deptsUpdated = 0;
        int deptErrors = 0;

        Map<String, Map<String, Object>> pending = new LinkedHashMap<>();
        for (Map<String, Object> row : deptRows) {
            String yzjId = str(row, "id");
            if (StringUtils.hasText(yzjId)) pending.put(yzjId, row);
        }
        for (int round = 0; round < 8 && !pending.isEmpty(); round++) {
            boolean progressed = false;
            Iterator<Map.Entry<String, Map<String, Object>>> iterator = pending.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<String, Map<String, Object>> entry = iterator.next();
                String yzjId = entry.getKey();
                Map<String, Object> row = entry.getValue();
                String parentYzjId = str(row, "parentId");
                Long parentId = null;
                if (StringUtils.hasText(parentYzjId)) {
                    parentId = orgIdByYzj.get(parentYzjId);
                    if (parentId == null) continue;
                }
                try {
                    Map.Entry<Organization, Boolean> result = upsertOrganization(yzjId, row, parentId, orgsById);
                    Organization org = result.getKey();
                    orgIdByYzj.put(yzjId, org.getId());
                    orgsById.put(org.getId(), org);
                    if (result.getValue()) deptsCreated++;
                    else deptsUpdated++;
                    iterator.remove();
                    progressed = true;
                } catch (Exception ex) {
                    deptErrors++;
                    log.warn("云之家组织同步失败 yzjId={} name={}：{}", yzjId, str(row, "name"), ex.getMessage());
                    iterator.remove();
                }
            }
            if (!progressed) break;
        }

        int personsCreated = 0;
        int personsUpdated = 0;
        int personErrors = 0;
        Set<String> seenOpenIds = new HashSet<>();
        for (Map<String, Object> row : personRows) {
            String openId = str(row, "openId");
            if (!StringUtils.hasText(openId)) continue;
            try {
                boolean created = upsertPerson(row, openId, orgIdByYzj, orgsById);
                if (created) personsCreated++;
                else personsUpdated++;
                seenOpenIds.add(openId);
            } catch (Exception ex) {
                personErrors++;
                log.warn("云之家人员同步失败 openId={} name={}：{}", openId, str(row, "name"), ex.getMessage());
            }
        }

        int deactivated = deactivateMissing(seenOpenIds);
        stats.put("deptsFetched", deptRows.size());
        stats.put("deptsCreated", deptsCreated);
        stats.put("deptsUpdated", deptsUpdated);
        stats.put("deptErrors", deptErrors);
        stats.put("personsFetched", personRows.size());
        stats.put("personsCreated", personsCreated);
        stats.put("personsUpdated", personsUpdated);
        stats.put("personsDeactivated", deactivated);
        stats.put("personErrors", personErrors);
        stats.put("elapsedMs", System.currentTimeMillis() - start);
        log.info("云之家通讯录同步完成：{}", stats);
        return stats;
    }

    private Map<Long, Organization> loadOrganizations() {
        Map<Long, Organization> map = new LinkedHashMap<>();
        for (Organization org : organizationMapper.selectList(null)) map.put(org.getId(), org);
        return map;
    }

    private Map.Entry<Organization, Boolean> upsertOrganization(String yzjId, Map<String, Object> row, Long parentId,
                                                                Map<Long, Organization> orgsById) {
        Organization org = organizationMapper.selectOne(new LambdaQueryWrapper<Organization>()
                .eq(Organization::getYzjDeptId, yzjId).last("LIMIT 1"));
        boolean existed = org != null;
        if (!existed) {
            LambdaQueryWrapper<Organization> byName = new LambdaQueryWrapper<Organization>()
                    .eq(Organization::getName, str(row, "name"));
            if (parentId == null) byName.isNull(Organization::getParentId);
            else byName.eq(Organization::getParentId, parentId);
            org = organizationMapper.selectOne(byName.last("LIMIT 1"));
            existed = org != null;
        }
        if (!existed) {
            org = new Organization();
            org.setStatus("active");
        }
        Integer parentLevel = parentId == null ? null : orgsById.get(parentId).getLevel();
        int level = parentId == null ? 1 : (parentLevel == null ? 1 : parentLevel) + 1;
        org.setName(str(row, "name"));
        org.setParentId(parentId);
        org.setLevel(level);
        org.setYzjDeptId(yzjId);
        org.setOrgType(parentId == null ? "GROUP" : (num(row, "businessUnit") == 1 ? "COMPANY" : "DEPT"));
        org.setStatus("active");
        boolean created = org.getId() == null;
        if (created) organizationMapper.insert(org);
        else organizationMapper.updateById(org);
        return new java.util.AbstractMap.SimpleEntry<>(org, created);
    }

    private boolean upsertPerson(Map<String, Object> row, String openId, Map<String, Long> orgIdByYzj,
                                 Map<Long, Organization> orgsById) {
        String jobNo = str(row, "jobNo");
        Person person = personMapper.selectOne(new LambdaQueryWrapper<Person>()
                .eq(Person::getYzjOpenId, openId).last("LIMIT 1"));
        if (person == null && StringUtils.hasText(jobNo)) {
            person = personMapper.selectOne(new LambdaQueryWrapper<Person>()
                    .eq(Person::getJobNumber, jobNo).last("LIMIT 1"));
        }
        boolean created = person == null;
        if (created) person = new Person();

        String yzjOrgId = str(row, "orgId");
        Long orgId = orgIdByYzj.get(yzjOrgId);
        if (orgId == null) orgId = findOrgByName(str(row, "department"), orgsById);

        person.setYzjOpenId(openId);
        person.setName(str(row, "name"));
        person.setPosition(str(row, "jobTitle"));
        person.setDept(str(row, "department"));
        person.setOrgId(orgId);
        person.setGroupId(rootIdOf(orgId, orgsById));
        person.setPhone(parsePhone(str(row, "contact")));
        person.setEmail(str(row, "email"));
        person.setStatus("1".equals(str(row, "status")) ? "active" : "inactive");
        if (StringUtils.hasText(jobNo)) {
            Person occupied = personMapper.selectOne(new LambdaQueryWrapper<Person>()
                    .eq(Person::getJobNumber, jobNo).last("LIMIT 1"));
            if (occupied == null || occupied.getId().equals(person.getId())) person.setJobNumber(jobNo);
        }
        if (created) personMapper.insert(person);
        else personMapper.updateById(person);
        return created;
    }

    private Long findOrgByName(String department, Map<Long, Organization> orgsById) {
        if (!StringUtils.hasText(department)) return null;
        String[] parts = department.split("\\\\");
        String leaf = parts[parts.length - 1].trim();
        for (Organization org : orgsById.values()) {
            if (leaf.equals(org.getName())) return org.getId();
        }
        return null;
    }

    private Long rootIdOf(Long orgId, Map<Long, Organization> orgsById) {
        Organization org = orgId == null ? null : orgsById.get(orgId);
        Set<Long> visited = new HashSet<>();
        while (org != null && org.getParentId() != null && visited.add(org.getId())) {
            org = orgsById.get(org.getParentId());
        }
        return org == null ? null : org.getId();
    }

    private int deactivateMissing(Set<String> seenOpenIds) {
        int count = 0;
        List<Person> all = personMapper.selectList(new LambdaQueryWrapper<Person>()
                .isNotNull(Person::getYzjOpenId).eq(Person::getStatus, "active"));
        for (Person person : all) {
            if (!seenOpenIds.contains(person.getYzjOpenId())) {
                person.setStatus("inactive");
                personMapper.updateById(person);
                count++;
            }
        }
        return count;
    }

    private String parsePhone(String contact) {
        if (!StringUtils.hasText(contact)) return null;
        try {
            JsonNode array = mapper.readTree(contact);
            for (JsonNode node : array) {
                if ("P".equals(node.path("type").asText())) {
                    String phone = node.path("value").asText("");
                    if (StringUtils.hasText(phone)) return phone;
                }
            }
        } catch (Exception ignored) {
            log.warn("云之家 contact 解析失败：{}", contact.substring(0, Math.min(120, contact.length())));
        }
        return null;
    }

    private static String str(Map<String, Object> row, String key) {
        Object value = row.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private static int num(Map<String, Object> row, String key) {
        Object value = row.get(key);
        if (value == null) return 0;
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
