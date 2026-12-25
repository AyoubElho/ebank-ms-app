package org.example.notificationservice.repository;

import org.example.notificationservice.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    boolean existsByEventId(String eventId);
    List<Notification> findByClientIdOrderByCreatedAtDesc(String clientId);
    long countByClientIdAndReadFlagFalse(String clientId);
    List<Notification> findAllByOrderByCreatedAtDesc();
}
