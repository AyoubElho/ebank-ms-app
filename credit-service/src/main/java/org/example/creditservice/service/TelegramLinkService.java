package org.example.creditservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.creditservice.dto.TelegramLinkStatusDto;
import org.example.creditservice.entity.TelegramLink;
import org.example.creditservice.repository.TelegramLinkRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class TelegramLinkService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Duration CODE_TTL = Duration.ofMinutes(15);

    private final TelegramLinkRepository telegramLinkRepository;

    @Transactional
    public TelegramLinkStatusDto generateLinkCode(String clientId, String clientEmail) {
        TelegramLink link = telegramLinkRepository.findByClientId(clientId)
                .orElseGet(() -> TelegramLink.builder()
                        .clientId(clientId)
                        .clientEmail(clientEmail)
                        .linked(false)
                        .build());

        String code;
        do {
            code = String.format("EBK-%06d", RANDOM.nextInt(1_000_000));
        } while (telegramLinkRepository.findByLinkCode(code).isPresent());

        link.setClientEmail(clientEmail);
        link.setLinkCode(code);
        link.setLinkCodeExpiresAt(Instant.now().plus(CODE_TTL));
        TelegramLink saved = telegramLinkRepository.save(link);
        log.info("Generated Telegram link code for clientId={}", clientId);
        return toDto(saved);
    }

    @Transactional(readOnly = true)
    public TelegramLinkStatusDto getStatus(String clientId) {
        return telegramLinkRepository.findByClientId(clientId)
                .map(this::toDto)
                .orElse(new TelegramLinkStatusDto(clientId, false, null, null, null, null));
    }

    @Transactional
    public void unlink(String clientId) {
        telegramLinkRepository.findByClientId(clientId).ifPresent(link -> {
            link.setTelegramChatId(null);
            link.setLinked(false);
            link.setLinkedAt(null);
            link.setLinkCode(null);
            link.setLinkCodeExpiresAt(null);
            telegramLinkRepository.save(link);
            log.info("Unlinked Telegram account for clientId={}", clientId);
        });
    }

    @Transactional
    public TelegramLink linkByCode(String rawCode, Long telegramChatId) {
        if (rawCode == null || rawCode.isBlank()) {
            throw new IllegalArgumentException("Code d'association manquant.");
        }
        if (telegramChatId == null) {
            throw new IllegalArgumentException("Identifiant Telegram manquant.");
        }
        String code = rawCode.trim().toUpperCase();
        TelegramLink link = telegramLinkRepository.findByLinkCode(code)
                .orElseThrow(() -> new IllegalArgumentException("Code d'association invalide : " + code));

        if (link.getLinkCodeExpiresAt() == null || link.getLinkCodeExpiresAt().isBefore(Instant.now())) {
            throw new IllegalStateException("Ce code d'association a expiré. Générez un nouveau code depuis votre espace Angular.");
        }

        // If this Telegram chatId was previously linked to another account, detach it cleanly
        Optional<TelegramLink> existingByChat = telegramLinkRepository.findByTelegramChatId(telegramChatId);
        if (existingByChat.isPresent() && !existingByChat.get().getClientId().equals(link.getClientId())) {
            TelegramLink other = existingByChat.get();
            other.setTelegramChatId(null);
            other.setLinked(false);
            other.setLinkedAt(null);
            telegramLinkRepository.saveAndFlush(other);
        }

        link.setTelegramChatId(telegramChatId);
        link.setLinked(true);
        link.setLinkedAt(Instant.now());
        link.setLinkCode(null);
        link.setLinkCodeExpiresAt(null);
        TelegramLink saved = telegramLinkRepository.save(link);
        log.info("Linked Telegram chatId={} to clientId={}", telegramChatId, saved.getClientId());
        return saved;
    }

    @Transactional(readOnly = true)
    public Optional<TelegramLink> findByTelegramChatId(Long telegramChatId) {
        return telegramLinkRepository.findByTelegramChatId(telegramChatId)
                .filter(TelegramLink::isLinked);
    }

    private TelegramLinkStatusDto toDto(TelegramLink link) {
        boolean codeValid = link.getLinkCode() != null
                && link.getLinkCodeExpiresAt() != null
                && link.getLinkCodeExpiresAt().isAfter(Instant.now());
        return new TelegramLinkStatusDto(
                link.getClientId(),
                link.isLinked(),
                link.getTelegramChatId(),
                codeValid ? link.getLinkCode() : null,
                codeValid ? link.getLinkCodeExpiresAt() : null,
                link.getLinkedAt()
        );
    }
}
