package com.stockhts.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Service
public class AlertDispatchService {

    private static final Logger log = LoggerFactory.getLogger(AlertDispatchService.class);

    private final RestClient restClient;

    @Value("${alert.telegram.enabled:false}")
    private boolean telegramEnabled;

    @Value("${alert.telegram.bot-token:}")
    private String telegramBotToken;

    @Value("${alert.telegram.chat-id:}")
    private String telegramChatId;

    @Value("${alert.discord.enabled:false}")
    private boolean discordEnabled;

    @Value("${alert.discord.webhook-url:}")
    private String discordWebhookUrl;

    public AlertDispatchService() {
        this.restClient = RestClient.builder().build();
    }

    public void dispatch(String level, String message) {
        if (telegramEnabled && !telegramBotToken.isBlank() && !telegramChatId.isBlank()) {
            sendTelegram(level, message);
        }
        if (discordEnabled && !discordWebhookUrl.isBlank()) {
            sendDiscord(level, message);
        }
    }

    private void sendTelegram(String level, String message) {
        try {
            String url = "https://api.telegram.org/bot" + telegramBotToken + "/sendMessage";
            restClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("chat_id", telegramChatId, "text", "[" + level + "] " + message))
                .retrieve()
                .toBodilessEntity();
        } catch (Exception e) {
            log.warn("Telegram alert dispatch failed", e);
        }
    }

    private void sendDiscord(String level, String message) {
        try {
            restClient.post()
                .uri(discordWebhookUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("content", "[" + level + "] " + message))
                .retrieve()
                .toBodilessEntity();
        } catch (Exception e) {
            log.warn("Discord alert dispatch failed", e);
        }
    }
}
