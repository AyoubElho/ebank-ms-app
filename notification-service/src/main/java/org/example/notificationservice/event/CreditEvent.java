package org.example.notificationservice.event;

import java.math.BigDecimal;
import java.time.Instant;

public record CreditEvent(
        String eventId,
        String eventType,
        String reference,
        String clientId,
        String clientEmail,
        BigDecimal amount,
        Integer durationMonths,
        String channel,
        String status,
        String motif,
        String advisorId,
        Instant createdAt,
        Instant decidedAt,
        Instant occurredAt
) {}
