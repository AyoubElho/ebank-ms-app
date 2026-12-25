package org.example.notificationservice.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.example.notificationservice.entity.Notification;
import org.example.notificationservice.repository.NotificationRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@Slf4j
public class CreditDecisionConsumer {

    private final NotificationRepository notificationRepository;
    private final ObjectMapper objectMapper;

    public CreditDecisionConsumer(
            NotificationRepository notificationRepository,
            @Qualifier("notificationObjectMapper") ObjectMapper objectMapper
    ) {
        this.notificationRepository = notificationRepository;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "${app.kafka.topic.credit-events:credit-events}", groupId = "notification-group")
    public void onCreditEvent(String payload) {
        try {
            CreditEvent event = objectMapper.readValue(payload, CreditEvent.class);

            if (!"CREDIT_DECIDED".equals(event.eventType())) {
                log.debug("Ignoring non-decision event {} [type={}] for ref={}",
                        event.eventId(), event.eventType(), event.reference());
                return;
            }

            if (event.eventId() == null || event.eventId().isBlank()) {
                log.warn("Received CREDIT_DECIDED event without eventId for ref={}, skipping", event.reference());
                return;
            }

            if (notificationRepository.existsByEventId(event.eventId())) {
                log.info("Duplicate event ignored (idempotency): eventId={} ref={}", event.eventId(), event.reference());
                return;
            }

            String decisionLabel = "ACCEPTEE".equals(event.status()) ? "ACCEPTÉE" : "REFUSÉE";
            String message = String.format(
                    "Votre demande de crédit %s (%s DH sur %d mois, canal %s) a été %s. Motif : %s",
                    event.reference(),
                    event.amount(),
                    event.durationMonths(),
                    event.channel(),
                    decisionLabel,
                    event.motif() != null ? event.motif() : "—"
            );

            Notification notification = Notification.builder()
                    .eventId(event.eventId())
                    .reference(event.reference())
                    .clientId(event.clientId())
                    .status(event.status())
                    .channel(event.channel())
                    .amount(event.amount())
                    .durationMonths(event.durationMonths())
                    .motif(event.motif())
                    .message(message)
                    .readFlag(false)
                    .occurredAt(event.occurredAt() != null ? event.occurredAt() : Instant.now())
                    .createdAt(Instant.now())
                    .build();

            notificationRepository.save(notification);
            log.info("Created notification for clientId={} ref={} eventId={} status={}",
                    event.clientId(), event.reference(), event.eventId(), event.status());
        } catch (DataIntegrityViolationException dup) {
            log.info("Duplicate event caught by unique constraint (idempotency): {}", dup.getMessage());
        } catch (Exception e) {
            log.error("Error processing credit event payload: {}", e.getMessage(), e);
        }
    }
}
