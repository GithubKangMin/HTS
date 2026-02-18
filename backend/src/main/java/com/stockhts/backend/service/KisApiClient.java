package com.stockhts.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockhts.backend.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.StringJoiner;

@Service
public class KisApiClient {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter EXPIRES_AT_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String liveBaseUrl;
    private final String mockBaseUrl;

    public KisApiClient(
        ObjectMapper objectMapper,
        @Value("${kis.live-base-url:https://openapi.koreainvestment.com:9443}") String liveBaseUrl,
        @Value("${kis.mock-base-url:https://openapivts.koreainvestment.com:29443}") String mockBaseUrl
    ) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
        this.liveBaseUrl = liveBaseUrl;
        this.mockBaseUrl = mockBaseUrl;
    }

    public TokenResult issueToken(String appKey, String secretKey, boolean mockInvestment) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("grant_type", "client_credentials");
        body.put("appkey", appKey);
        body.put("appsecret", secretKey);

        String response = send(
            "POST",
            resolveBaseUrl(mockInvestment) + KisApiMapping.OAUTH_TOKEN,
            Map.of("content-type", "application/json; charset=utf-8"),
            writeJson(body)
        );

        JsonNode json = readJson(response);
        String accessToken = text(json, "access_token");
        if (accessToken.isBlank()) {
            throw convertError(400, json, "토큰 발급에 실패했습니다.");
        }

        String tokenType = text(json, "token_type");
        if (tokenType.isBlank()) {
            tokenType = "Bearer";
        }

        Instant expiresAt = parseExpiry(json);
        return new TokenResult(accessToken, tokenType, expiresAt);
    }

    public void revokeToken(String appKey, String secretKey, String token, boolean mockInvestment) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("appkey", appKey);
        body.put("appsecret", secretKey);
        body.put("token", token);

        String response = send(
            "POST",
            resolveBaseUrl(mockInvestment) + KisApiMapping.OAUTH_REVOKE,
            Map.of("content-type", "application/json; charset=utf-8"),
            writeJson(body)
        );

        JsonNode json = readJson(response);
        int code = intValue(json, "code");
        if (code != 0 && code != 200) {
            throw convertError(400, json, "토큰 폐기에 실패했습니다.");
        }
    }

    public JsonNode get(KisSessionContext session, String path, String trId, Map<String, String> query, boolean mockSupported) {
        ensureMockSupport(session, mockSupported);
        String fullUrl = buildUrl(resolveBaseUrl(session.mockInvestment()) + path, query);
        String response = send(
            "GET",
            fullUrl,
            authHeaders(session, trId),
            ""
        );
        JsonNode json = readJson(response);
        validateRtCode(json);
        return json;
    }

    public JsonNode post(
        KisSessionContext session,
        String path,
        String trId,
        Map<String, Object> body,
        boolean mockSupported,
        boolean hashRequired
    ) {
        ensureMockSupport(session, mockSupported);
        String bodyJson = writeJson(body);
        Map<String, String> headers = new LinkedHashMap<>(authHeaders(session, trId));
        if (hashRequired) {
            String hashKey = requestHashKey(resolveBaseUrl(session.mockInvestment()), session.appKey(), session.secretKey(), bodyJson);
            headers.put("hashkey", hashKey);
        }

        String response = send(
            "POST",
            resolveBaseUrl(session.mockInvestment()) + path,
            headers,
            bodyJson
        );
        JsonNode json = readJson(response);
        validateRtCode(json);
        return json;
    }

    private Map<String, String> authHeaders(KisSessionContext session, String trId) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("content-type", "application/json; charset=utf-8");
        headers.put("authorization", "Bearer " + session.accessToken());
        headers.put("appkey", session.appKey());
        headers.put("appsecret", session.secretKey());
        headers.put("tr_id", trId);
        headers.put("custtype", "P");
        return headers;
    }

    private String requestHashKey(String baseUrl, String appKey, String secretKey, String bodyJson) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("content-type", "application/json; charset=utf-8");
        headers.put("appkey", appKey);
        headers.put("appsecret", secretKey);

        String response = send(
            "POST",
            baseUrl + KisApiMapping.HASHKEY,
            headers,
            bodyJson
        );
        JsonNode json = readJson(response);
        String hash = text(json, "HASH", "hash");
        if (hash.isBlank()) {
            throw convertError(400, json, "해시키 발급에 실패했습니다.");
        }
        return hash;
    }

    private String send(String method, String url, Map<String, String> headers, String body) {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .timeout(Duration.ofSeconds(15));

        for (Map.Entry<String, String> entry : headers.entrySet()) {
            builder.header(entry.getKey(), entry.getValue());
        }

        if ("POST".equals(method)) {
            builder.POST(HttpRequest.BodyPublishers.ofString(body));
        } else {
            builder.GET();
        }

        try {
            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 400) {
                JsonNode bodyNode = safeReadJson(response.body());
                throw convertError(response.statusCode(), bodyNode, "한국투자 API 호출에 실패했습니다.");
            }
            return response.body() == null ? "{}" : response.body();
        } catch (IOException | InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiException(1999, "한국투자 API 통신 중 오류가 발생했습니다.");
        }
    }

    private void validateRtCode(JsonNode json) {
        String rtCd = text(json, "rt_cd");
        if (!rtCd.isBlank() && !"0".equals(rtCd)) {
            throw convertError(400, json, "한국투자 API 응답 오류입니다.");
        }
    }

    private void ensureMockSupport(KisSessionContext session, boolean mockSupported) {
        if (session.mockInvestment() && !mockSupported) {
            throw new ApiException(1517, "해당 기능은 모의투자를 지원하지 않습니다.");
        }
    }

    private String resolveBaseUrl(boolean mockInvestment) {
        return mockInvestment ? mockBaseUrl : liveBaseUrl;
    }

    private String buildUrl(String base, Map<String, String> query) {
        if (query == null || query.isEmpty()) {
            return base;
        }

        StringJoiner joiner = new StringJoiner("&");
        for (Map.Entry<String, String> entry : query.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()) {
                continue;
            }
            String key = URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8);
            String value = URLEncoder.encode(entry.getValue() == null ? "" : entry.getValue(), StandardCharsets.UTF_8);
            joiner.add(key + "=" + value);
        }

        String qs = joiner.toString();
        if (qs.isBlank()) {
            return base;
        }
        return base + "?" + qs;
    }

    private Instant parseExpiry(JsonNode json) {
        String expiresAt = text(json, "access_token_token_expired");
        if (!expiresAt.isBlank()) {
            try {
                return LocalDateTime.parse(expiresAt, EXPIRES_AT_FORMAT).atZone(KST).toInstant();
            } catch (DateTimeParseException ignored) {
                // fallback below
            }
        }

        long expiresIn = longValue(json, "expires_in");
        if (expiresIn > 0) {
            return Instant.now().plusSeconds(expiresIn);
        }

        return Instant.now().plus(Duration.ofHours(24));
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (IOException e) {
            throw new ApiException(1999, "요청 본문 생성에 실패했습니다.");
        }
    }

    private JsonNode readJson(String body) {
        try {
            return objectMapper.readTree(body == null || body.isBlank() ? "{}" : body);
        } catch (IOException e) {
            throw new ApiException(1999, "응답 해석에 실패했습니다.");
        }
    }

    private JsonNode safeReadJson(String body) {
        try {
            return objectMapper.readTree(body == null || body.isBlank() ? "{}" : body);
        } catch (IOException e) {
            return objectMapper.createObjectNode();
        }
    }

    private ApiException convertError(int statusCode, JsonNode body, String fallbackMessage) {
        String msgCd = text(body, "msg_cd", "error_code", "code");
        String msg = text(body, "msg1", "error_description", "message", "error");
        if (msg.isBlank()) {
            msg = fallbackMessage;
        }

        String upperCode = msgCd.toUpperCase();
        String lowerMsg = msg.toLowerCase();

        if (statusCode == 429 || upperCode.startsWith("EGW002") || lowerMsg.contains("요청") && lowerMsg.contains("초과")) {
            return new ApiException(1700, "요청 한도를 초과했습니다. 잠시 후 다시 시도하세요.");
        }

        if (upperCode.contains("TOKEN") || upperCode.contains("AUTH")
            || lowerMsg.contains("token") || lowerMsg.contains("토큰") || lowerMsg.contains("인증")) {
            return new ApiException(8005, msg);
        }

        if (statusCode >= 500) {
            return new ApiException(1999, "한국투자 API 서버 오류가 발생했습니다.");
        }

        return new ApiException(1517, msg);
    }

    private String text(JsonNode node, String... keys) {
        if (node == null || keys == null) {
            return "";
        }
        for (String key : keys) {
            if (key == null || key.isBlank()) {
                continue;
            }
            JsonNode value = node.get(key);
            if (value != null && !value.isNull()) {
                String text = value.asText("").trim();
                if (!text.isBlank()) {
                    return text;
                }
            }
        }
        return "";
    }

    private int intValue(JsonNode node, String key) {
        String value = text(node, key);
        if (value.isBlank()) {
            return 0;
        }
        try {
            return Integer.parseInt(value.replaceAll("[^0-9-]", ""));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private long longValue(JsonNode node, String key) {
        String value = text(node, key);
        if (value.isBlank()) {
            return 0L;
        }
        try {
            return Long.parseLong(value.replaceAll("[^0-9-]", ""));
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    public record TokenResult(String accessToken, String tokenType, Instant expiresAt) {
    }
}
