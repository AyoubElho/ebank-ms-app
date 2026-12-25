package org.example.creditservice.dto;

import org.example.creditservice.entity.CreditRequest;
import org.example.creditservice.entity.CreditStatus;
import org.example.creditservice.entity.SubmissionChannel;

import java.math.BigDecimal;
import java.time.Instant;

public record CreditResponseDto(
        Long id,
        String reference,
        String clientId,
        String clientEmail,
        BigDecimal amount,
        Integer durationMonths,
        SubmissionChannel channel,
        CreditStatus status,
        String motif,
        String advisorId,
        Instant createdAt,
        Instant decidedAt,
        String lastEventId,
        String lastEventType
) {
    public static CreditResponseDto from(CreditRequest cr) {
        return new CreditResponseDto(
                cr.getId(),
                cr.getReference(),
                cr.getClientId(),
                cr.getClientEmail(),
                cr.getAmount(),
                cr.getDurationMonths(),
                cr.getChannel(),
                cr.getStatus(),
                cr.getMotif(),
                cr.getAdvisorId(),
                cr.getCreatedAt(),
                cr.getDecidedAt(),
                cr.getLastEventId(),
                cr.getLastEventType()
        );
    }
}
