package org.example.creditservice.dto;

import java.time.Instant;

public record TelegramLinkStatusDto(
        String clientId,
        boolean linked,
        Long telegramChatId,
        String linkCode,
        Instant linkCodeExpiresAt,
        Instant linkedAt
) {}
