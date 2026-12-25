package org.example.creditservice.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "telegram_links", indexes = {
        @Index(name = "idx_tg_client", columnList = "clientId", unique = true),
        @Index(name = "idx_tg_chat", columnList = "telegramChatId", unique = true),
        @Index(name = "idx_tg_code", columnList = "linkCode", unique = true)
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TelegramLink {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String clientId;

    @Column(length = 150)
    private String clientEmail;

    @Column(unique = true)
    private Long telegramChatId;

    @Column(unique = true, length = 32)
    private String linkCode;

    private Instant linkCodeExpiresAt;

    @Column(nullable = false)
    private boolean linked;

    private Instant linkedAt;
}
