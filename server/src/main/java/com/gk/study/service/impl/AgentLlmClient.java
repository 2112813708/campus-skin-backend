package com.gk.study.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI-compatible chat completion client.
 *
 * The platform remains operational when no model is configured; in that case
 * the local tool agent builds the reply from verified business data.
 */
@Component
public class AgentLlmClient {

    private static final Logger log = LoggerFactory.getLogger(AgentLlmClient.class);

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${agent.llm.base-url:}")
    private String baseUrl;

    @Value("${agent.llm.api-key:}")
    private String apiKey;

    @Value("${agent.llm.model:}")
    private String model;

    @Value("${agent.llm.timeout-seconds:45}")
    private int timeoutSeconds;

    public boolean isConfigured() {
        return StringUtils.hasText(baseUrl) && StringUtils.hasText(apiKey) && StringUtils.hasText(model);
    }

    public String modelName() {
        return model;
    }

    public String complete(String systemPrompt, String conversationContext, String userMessage) {
        if (!isConfigured()) {
            return null;
        }
        HttpURLConnection connection = null;
        try {
            String endpoint = baseUrl.endsWith("/")
                    ? baseUrl + "chat/completions"
                    : baseUrl + "/chat/completions";
            connection = (HttpURLConnection) new URL(endpoint).openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(Math.max(3000, timeoutSeconds * 500));
            connection.setReadTimeout(timeoutSeconds * 1000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Authorization", "Bearer " + apiKey);

            List<Map<String, String>> messages = new ArrayList<>();
            messages.add(message("system", systemPrompt));
            if (StringUtils.hasText(conversationContext)) {
                messages.add(message("system", "最近对话上下文：\n" + conversationContext));
            }
            messages.add(message("user", userMessage));

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("model", model);
            payload.put("messages", messages);
            payload.put("temperature", 0.2);
            payload.put("max_tokens", 320);

            byte[] body = objectMapper.writeValueAsBytes(payload);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(body);
            }
            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 300
                    ? connection.getInputStream()
                    : connection.getErrorStream();
            String response = read(stream);
            if (status < 200 || status >= 300) {
                log.warn("Agent model request failed with status {}: {}", status, limit(response, 500));
                return null;
            }
            JsonNode root = objectMapper.readTree(response);
            JsonNode content = root.path("choices").path(0).path("message").path("content");
            return content.isMissingNode() || content.asText().trim().isEmpty() ? null : content.asText().trim();
        } catch (Exception e) {
            log.warn("Agent model request failed: {}", e.getMessage());
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private Map<String, String> message(String role, String content) {
        Map<String, String> message = new LinkedHashMap<>();
        message.put("role", role);
        message.put("content", content);
        return message;
    }

    private String read(InputStream stream) throws Exception {
        if (stream == null) {
            return "";
        }
        StringBuilder result = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                result.append(line);
            }
        }
        return result.toString();
    }

    private String limit(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}
