package org.example.creditservice.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "credit_requests", indexes = {
        @Index(name = "idx_credit_ref", columnList = "reference", unique = true),
        @Index(name = "idx_credit_client", columnList = "clientId"),
        @Index(name = "idx_credit_status", columnList = "status")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CreditRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 32)
    private String reference;

    @Column(nullable = false, length = 100)
    private String clientId;

    @Column(length = 150)
    private String clientEmail;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false)
    private Integer durationMonths;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SubmissionChannel channel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CreditStatus status;

    @Column(length = 1000)
    private String motif;

    @Column(length = 100)
    private String advisorId;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant decidedAt;

    @Column(length = 64)
    private String lastEventId;

    @Column(length = 40)
    private String lastEventType;
}
