package org.example.auditservice.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.example.auditservice.entity.AuditEntry;
import org.example.auditservice.repository.AuditEntryRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@Slf4j
public class CreditAuditConsumer {

    private final AuditEntryRepository auditEntryRepository;
    private final ObjectMapper objectMapper;

    public CreditAuditConsumer(
            AuditEntryRepository auditEntryRepository,
            @Qualifier("auditObjectMapper") ObjectMapper objectMapper
    ) {
        this.auditEntryRepository = auditEntryRepository;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "${app.kafka.topic.credit-events:credit-events}", groupId = "audit-group")
    public void onCreditEvent(ConsumerRecord<String, String> record) {
        try {
            CreditEvent event = objectMapper.readValue(record.value(), CreditEvent.class);

            if (event.eventId() == null || event.eventId().isBlank()) {
                log.warn("Audit skipping event without eventId: ref={}", record.key());
                return;
            }

            if (auditEntryRepository.existsByEventId(event.eventId())) {
                log.info("Audit duplicate event ignored (idempotency): eventId={} ref={}",
                        event.eventId(), event.reference());
                return;
            }

            AuditEntry entry = AuditEntry.builder()
                    .eventId(event.eventId())
                    .eventType(event.eventType())
                    .reference(event.reference())
                    .clientId(event.clientId())
                    .advisorId(event.advisorId())
                    .amount(event.amount())
                    .durationMonths(event.durationMonths())
                    .channel(event.channel())
                    .status(event.status())
                    .motif(event.motif())
                    .kafkaPartition(record.partition())
                    .kafkaOffset(record.offset())
                    .occurredAt(event.occurredAt() != null ? event.occurredAt() : Instant.now())
                    .recordedAt(Instant.now())
                    .build();

            auditEntryRepository.save(entry);
            log.info("Audit recorded eventId={} [type={}] ref={} partition={} offset={}",
                    event.eventId(), event.eventType(), event.reference(), record.partition(), record.offset());
        } catch (DataIntegrityViolationException dup) {
            log.info("Audit duplicate event caught by unique constraint: {}", dup.getMessage());
        } catch (Exception e) {
            log.error("Audit error processing Kafka record: {}", e.getMessage(), e);
        }
    }
}
