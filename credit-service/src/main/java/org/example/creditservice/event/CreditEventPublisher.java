package org.example.creditservice.event;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@Slf4j
public class CreditEventPublisher {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Value("${app.kafka.topic.credit-events:credit-events}")
    private String topic;

    public CreditEventPublisher(
            KafkaTemplate<String, String> kafkaTemplate,
            @Qualifier("creditObjectMapper") ObjectMapper objectMapper
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * Publishes the CreditEvent ONLY after the surrounding DB transaction commits.
     * Uses the credit request reference as the Kafka message key.
     */
    public void publishAfterCommit(CreditEvent event) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    sendNow(event);
                }
            });
        } else {
            sendNow(event);
        }
    }

    public void sendNow(CreditEvent event) {
        try {
            String payload = objectMapper.writeValueAsString(event);
            kafkaTemplate.send(topic, event.reference(), payload)
                    .whenComplete((result, ex) -> {
                        if (ex != null) {
                            log.error("Failed to publish Kafka event {} for ref {}: {}",
                                    event.eventId(), event.reference(), ex.getMessage());
                        } else {
                            log.info("Published Kafka event {} [type={}] key={} partition={} offset={}",
                                    event.eventId(),
                                    event.eventType(),
                                    event.reference(),
                                    result.getRecordMetadata().partition(),
                                    result.getRecordMetadata().offset());
                        }
                    });
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize CreditEvent {}: {}", event.eventId(), e.getMessage());
            throw new IllegalStateException("Cannot serialize CreditEvent", e);
        }
    }
}
