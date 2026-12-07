package com.tedri.assetmanager.yunzhijia;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tedri.assetmanager.common.BusinessException;
import com.tedri.assetmanager.common.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 云之家通讯录客户端：只读拉取组织与人员，鉴权方式与 CRM 实测方案一致。 */
@Slf4j
@Component
public class YzjContactClient {
    private static final String TOKEN_PATH = "/gateway/oauth2/token/getAccessToken";
    private static final String PERSON_PATH = "/gateway/openimport/open/person/getall";
    private static final String DEPT_PATH = "/gateway/openimport/open/dept/getall";
    private static final int PAGE_SIZE = 500;

    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    @Value("${app.yzj.base-url:https://www.yunzhijia.com}")
    private String baseUrl;
    @Value("${app.yzj.ecp-id:}")
    private String eid;
    @Value("${app.yzj.contact-secret:}")
    private String contactSecret;
    @Value("${app.yzj.org-secret:}")
    private String orgSecret;

    /** 拉取全量人员：openId / jobNo / jobTitle / orgId / department / status / contact 等。 */
    public List<Map<String, Object>> fetchAllPersons() {
        require(contactSecret, "YZJ_CONTACT_SECRET", "通讯录密钥");
        require(eid, "YZJ_ECP_ID", "企业 ID");
        return fetchAll(accessToken(), PERSON_PATH, false, "人员");
    }

    /** 拉取全量组织：id / parentId / name / businessUnit（1=公司）。 */
    public List<Map<String, Object>> fetchAllDepartments() {
        require(orgSecret, "YZJ_ORG_SECRET", "组织服务密钥");
        require(eid, "YZJ_ECP_ID", "企业 ID");
        return fetchAll(accessToken(), DEPT_PATH, true, "组织");
    }

    private List<Map<String, Object>> fetchAll(String token, String path, boolean withOrgSecret, String label) {
        List<Map<String, Object>> all = new ArrayList<>();
        int begin = 0;
        while (all.size() < 10000) {
            JsonNode list = extractList(fetchPage(token, path, begin, withOrgSecret, label));
            if (list.size() == 0) break;
            for (JsonNode node : list) {
                all.add(mapper.convertValue(node, new TypeReference<Map<String, Object>>() {
                }));
            }
            if (list.size() < PAGE_SIZE) break;
            begin += list.size();
        }
        log.info("云之家{}拉取完成：{} 条", label, all.size());
        return all;
    }

    private String accessToken() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("eid", eid);
        body.put("secret", contactSecret);
        body.put("timestamp", System.currentTimeMillis());
        body.put("scope", "resGroupSecret");
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + TOKEN_PATH))
                    .timeout(Duration.ofSeconds(20))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            JsonNode root = mapper.readTree(response.body());
            if (!root.path("success").asBoolean(false)) {
                throw fail("云之家鉴权失败：" + shortMessage(root));
            }
            String token = root.path("data").path("accessToken").asText(null);
            if (!StringUtils.hasText(token)) throw fail("云之家鉴权失败：未返回 accessToken");
            return token;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw fail("云之家鉴权请求失败：" + e.getMessage());
        }
    }

    private JsonNode fetchPage(String token, String path, int begin, boolean withOrgSecret, String label) {
        Map<String, Object> page = new LinkedHashMap<>();
        page.put("begin", begin);
        page.put("count", PAGE_SIZE);
        String form;
        String url;
        try {
            form = "eid=" + URLEncoder.encode(eid, StandardCharsets.UTF_8)
                    + "&data=" + URLEncoder.encode(mapper.writeValueAsString(page), StandardCharsets.UTF_8);
            url = baseUrl + path + "?accessToken=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw fail("云之家" + label + "参数构造失败：" + e.getMessage());
        }
        Exception lastError = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofSeconds(40))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8));
                if (withOrgSecret) builder.header("orgSecret", orgSecret);
                HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                JsonNode root = mapper.readTree(response.body());
                if (!root.path("success").asBoolean(false)) {
                    throw fail("云之家" + label + "拉取失败：" + shortMessage(root));
                }
                return root.path("data");
            } catch (BusinessException e) {
                throw e;
            } catch (Exception e) {
                lastError = e;
                log.warn("云之家{}第{}次请求失败：{}", label, attempt + 1, e.getMessage());
                if (attempt < 2) {
                    try {
                        Thread.sleep(500L * (attempt + 1));
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
        throw fail("云之家" + label + "拉取失败：" + (lastError == null ? "" : lastError.getMessage()));
    }

    private JsonNode extractList(JsonNode data) {
        if (data.isArray()) return data;
        for (String key : List.of("persons", "list", "data", "items")) {
            JsonNode list = data.path(key);
            if (list.isArray()) return list;
        }
        return mapper.createArrayNode();
    }

    private static void require(String value, String envKey, String label) {
        if (!StringUtils.hasText(value)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, label + "未配置：请在 .env 填写 " + envKey);
        }
    }

    private static BusinessException fail(String message) {
        return new BusinessException(ErrorCode.BAD_REQUEST, message);
    }

    private static String shortMessage(JsonNode root) {
        String error = root.path("error").asText("");
        if (!StringUtils.hasText(error)) error = root.path("errorMsg").asText("");
        String code = root.path("errorCode").asText("");
        return StringUtils.hasText(code) ? code + " " + error : error;
    }
}
