package org.example.creditservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.creditservice.dto.CreditResponseDto;
import org.example.creditservice.dto.DashboardResponseDto;
import org.example.creditservice.entity.CreditRequest;
import org.example.creditservice.entity.CreditStatus;
import org.example.creditservice.entity.SubmissionChannel;
import org.example.creditservice.event.CreditEvent;
import org.example.creditservice.event.CreditEventPublisher;
import org.example.creditservice.repository.CreditRequestRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.*;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class CreditRequestService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private final CreditRequestRepository creditRequestRepository;
    private final CreditEventPublisher eventPublisher;

    @Transactional
    public CreditResponseDto createRequest(
            String clientId,
            String clientEmail,
            BigDecimal amount,
            Integer durationMonths,
            SubmissionChannel channel
    ) {
        validateAmountAndDuration(amount, durationMonths);

        Instant now = Instant.now();
        String reference = generateReference();
        String eventId = UUID.randomUUID().toString();

        CreditRequest request = CreditRequest.builder()
                .reference(reference)
                .clientId(clientId)
                .clientEmail(clientEmail)
                .amount(amount)
                .durationMonths(durationMonths)
                .channel(channel)
                .status(CreditStatus.EN_ATTENTE)
                .createdAt(now)
                .lastEventId(eventId)
                .lastEventType("CREDIT_CREATED")
                .build();

        CreditRequest saved = creditRequestRepository.save(request);
        log.info("Created credit request ref={} client={} channel={} amount={} duration={}",
                saved.getReference(), saved.getClientId(), saved.getChannel(), saved.getAmount(), saved.getDurationMonths());

        CreditEvent event = new CreditEvent(
                eventId,
                "CREDIT_CREATED",
                saved.getReference(),
                saved.getClientId(),
                saved.getClientEmail(),
                saved.getAmount(),
                saved.getDurationMonths(),
                saved.getChannel().name(),
                saved.getStatus().name(),
                null,
                null,
                saved.getCreatedAt(),
                null,
                now
        );
        eventPublisher.publishAfterCommit(event);

        return CreditResponseDto.from(saved);
    }

    @Transactional(readOnly = true)
    public List<CreditResponseDto> findByClient(String clientId) {
        return creditRequestRepository.findByClientIdOrderByCreatedAtDesc(clientId)
                .stream()
                .map(CreditResponseDto::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public CreditResponseDto findByReferenceAuthorized(String reference, String requesterUsername, boolean isAdvisor) {
        CreditRequest cr = creditRequestRepository.findByReference(reference)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Demande introuvable : " + reference));

        if (!isAdvisor && !cr.getClientId().equals(requesterUsername)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé : vous ne pouvez consulter que vos propres demandes.");
        }
        return CreditResponseDto.from(cr);
    }

    @Transactional(readOnly = true)
    public List<CreditResponseDto> findAllFiltered(CreditStatus status, SubmissionChannel channel, LocalDate from, LocalDate to) {
        return filterByDate(creditRequestRepository.findAllByOrderByCreatedAtDesc(), from, to)
                .stream()
                .filter(cr -> status == null || cr.getStatus() == status)
                .filter(cr -> channel == null || cr.getChannel() == channel)
                .map(CreditResponseDto::from)
                .toList();
    }

    @Transactional
    public CreditResponseDto decide(String reference, CreditStatus decision, String motif, String advisorId) {
        if (decision != CreditStatus.ACCEPTEE && decision != CreditStatus.REFUSEE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La décision doit être ACCEPTEE ou REFUSEE.");
        }
        if (motif == null || motif.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Le motif de la décision est obligatoire.");
        }

        CreditRequest cr = creditRequestRepository.findByReference(reference)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Demande introuvable : " + reference));

        if (cr.getStatus() != CreditStatus.EN_ATTENTE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cette demande a déjà été traitée (" + cr.getStatus() + ") et conserve sa décision.");
        }

        Instant now = Instant.now();
        String eventId = UUID.randomUUID().toString();

        cr.setStatus(decision);
        cr.setMotif(motif.trim());
        cr.setAdvisorId(advisorId);
        cr.setDecidedAt(now);
        cr.setLastEventId(eventId);
        cr.setLastEventType("CREDIT_DECIDED");

        CreditRequest saved = creditRequestRepository.save(cr);
        log.info("Decided credit request ref={} decision={} advisor={}",
                saved.getReference(), saved.getStatus(), saved.getAdvisorId());

        CreditEvent event = new CreditEvent(
                eventId,
                "CREDIT_DECIDED",
                saved.getReference(),
                saved.getClientId(),
                saved.getClientEmail(),
                saved.getAmount(),
                saved.getDurationMonths(),
                saved.getChannel().name(),
                saved.getStatus().name(),
                saved.getMotif(),
                saved.getAdvisorId(),
                saved.getCreatedAt(),
                saved.getDecidedAt(),
                now
        );
        eventPublisher.publishAfterCommit(event);

        return CreditResponseDto.from(saved);
    }

    @Transactional(readOnly = true)
    public DashboardResponseDto getDashboard(LocalDate from, LocalDate to) {
        List<CreditRequest> list = filterByDate(creditRequestRepository.findAllByOrderByCreatedAtDesc(), from, to);

        long total = list.size();
        long pending = list.stream().filter(cr -> cr.getStatus() == CreditStatus.EN_ATTENTE).count();
        long accepted = list.stream().filter(cr -> cr.getStatus() == CreditStatus.ACCEPTEE).count();
        long refused = list.stream().filter(cr -> cr.getStatus() == CreditStatus.REFUSEE).count();
        long angular = list.stream().filter(cr -> cr.getChannel() == SubmissionChannel.ANGULAR).count();
        long telegram = list.stream().filter(cr -> cr.getChannel() == SubmissionChannel.TELEGRAM).count();

        List<Long> delaysSeconds = list.stream()
                .filter(cr -> cr.getStatus() != CreditStatus.EN_ATTENTE && cr.getDecidedAt() != null)
                .map(cr -> Duration.between(cr.getCreatedAt(), cr.getDecidedAt()).getSeconds())
                .filter(s -> s >= 0)
                .toList();

        Double avgMinutes = null;
        String avgFormatted = "—";
        if (!delaysSeconds.isEmpty()) {
            double avgSec = delaysSeconds.stream().mapToLong(Long::longValue).average().orElse(0.0);
            avgMinutes = Math.round((avgSec / 60.0) * 100.0) / 100.0;
            avgFormatted = formatDelay((long) Math.round(avgSec));
        }

        return new DashboardResponseDto(
                total, pending, accepted, refused, angular, telegram, avgMinutes, avgFormatted, from, to
        );
    }

    @Transactional(readOnly = true)
    public CreditEvent replayLastEvent(String reference) {
        CreditRequest cr = creditRequestRepository.findByReference(reference)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Demande introuvable : " + reference));

        Instant occurredAt = cr.getDecidedAt() != null ? cr.getDecidedAt() : cr.getCreatedAt();
        String eventId = cr.getLastEventId() != null ? cr.getLastEventId() : UUID.randomUUID().toString();
        String eventType = cr.getLastEventType() != null ? cr.getLastEventType()
                : (cr.getStatus() == CreditStatus.EN_ATTENTE ? "CREDIT_CREATED" : "CREDIT_DECIDED");

        CreditEvent event = new CreditEvent(
                eventId,
                eventType,
                cr.getReference(),
                cr.getClientId(),
                cr.getClientEmail(),
                cr.getAmount(),
                cr.getDurationMonths(),
                cr.getChannel().name(),
                cr.getStatus().name(),
                cr.getMotif(),
                cr.getAdvisorId(),
                cr.getCreatedAt(),
                cr.getDecidedAt(),
                occurredAt
        );
        eventPublisher.sendNow(event);
        log.info("Replayed Kafka eventId={} [type={}] for ref={}", eventId, eventType, reference);
        return event;
    }

    private void validateAmountAndDuration(BigDecimal amount, Integer durationMonths) {
        if (amount == null || amount.compareTo(BigDecimal.valueOf(1000)) < 0 || amount.compareTo(BigDecimal.valueOf(10_000_000)) > 0) {
            throw new IllegalArgumentException("Le montant doit être compris entre 1 000 DH et 10 000 000 DH.");
        }
        if (durationMonths == null || durationMonths < 1 || durationMonths > 360) {
            throw new IllegalArgumentException("La durée doit être comprise entre 1 et 360 mois.");
        }
    }

    private List<CreditRequest> filterByDate(List<CreditRequest> list, LocalDate from, LocalDate to) {
        ZoneId zone = ZoneId.systemDefault();
        Instant fromInstant = from != null ? from.atStartOfDay(zone).toInstant() : null;
        Instant toInstant = to != null ? to.plusDays(1).atStartOfDay(zone).toInstant() : null;

        return list.stream()
                .filter(cr -> fromInstant == null || !cr.getCreatedAt().isBefore(fromInstant))
                .filter(cr -> toInstant == null || cr.getCreatedAt().isBefore(toInstant))
                .toList();
    }

    private String generateReference() {
        int year = LocalDate.now().getYear();
        String ref;
        do {
            ref = String.format("CR-%d-%06d", year, RANDOM.nextInt(1_000_000));
        } while (creditRequestRepository.findByReference(ref).isPresent());
        return ref;
    }

    private String formatDelay(long totalSeconds) {
        if (totalSeconds < 60) {
            return totalSeconds + " s";
        }
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        if (minutes < 60) {
            return minutes + " min " + seconds + " s";
        }
        long hours = minutes / 60;
        long remMin = minutes % 60;
        return hours + " h " + remMin + " min";
    }
}
