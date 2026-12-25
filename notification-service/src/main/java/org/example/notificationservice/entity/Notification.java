package org.example.notificationservice.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "notifications", indexes = {
        @Index(name = "idx_notif_event_id", columnList = "eventId", unique = true),
        @Index(name = "idx_notif_client", columnList = "clientId")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String eventId;

    @Column(nullable = false, length = 32)
    private String reference;

    @Column(nullable = false, length = 100)
    private String clientId;

    @Column(length = 20)
    private String status;

    @Column(length = 20)
    private String channel;

    @Column(precision = 15, scale = 2)
    private BigDecimal amount;

    private Integer durationMonths;

    @Column(length = 1000)
    private String motif;

    @Column(nullable = false, length = 1500)
    private String message;

    @Column(nullable = false)
    private boolean readFlag;

    @Column(nullable = false)
    private Instant occurredAt;

    @Column(nullable = false)
    private Instant createdAt;
}
