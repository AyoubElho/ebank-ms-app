package org.example.creditservice.dto;

import java.time.LocalDate;

public record DashboardResponseDto(
        long totalCount,
        long pendingCount,
        long acceptedCount,
        long refusedCount,
        long angularCount,
        long telegramCount,
        Double averageDecisionDelayMinutes,
        String averageDecisionDelayFormatted,
        LocalDate fromDate,
        LocalDate toDate
) {}
