package org.example.auditservice.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "audit_entries", indexes = {
        @Index(name = "idx_audit_event_id", columnList = "eventId", unique = true),
        @Index(name = "idx_audit_ref", columnList = "reference")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AuditEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String eventId;

    @Column(nullable = false, length = 40)
    private String eventType;

    @Column(nullable = false, length = 32)
    private String reference;

    @Column(nullable = false, length = 100)
    private String clientId;

    @Column(length = 100)
    private String advisorId;

    @Column(precision = 15, scale = 2)
    private BigDecimal amount;

    private Integer durationMonths;

    @Column(length = 20)
    private String channel;

    @Column(length = 20)
    private String status;

    @Column(length = 1000)
    private String motif;

    private Integer kafkaPartition;

    private Long kafkaOffset;

    @Column(nullable = false)
    private Instant occurredAt;

    @Column(nullable = false)
    private Instant recordedAt;
}
