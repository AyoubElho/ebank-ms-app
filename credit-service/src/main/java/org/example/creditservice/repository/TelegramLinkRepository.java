package org.example.creditservice.repository;

import org.example.creditservice.entity.TelegramLink;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TelegramLinkRepository extends JpaRepository<TelegramLink, Long> {
    Optional<TelegramLink> findByClientId(String clientId);
    Optional<TelegramLink> findByTelegramChatId(Long telegramChatId);
    Optional<TelegramLink> findByLinkCode(String linkCode);
}
