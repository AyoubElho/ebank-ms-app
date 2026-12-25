package org.example.notificationservice.ws;

import lombok.RequiredArgsConstructor;
import org.example.notificationservice.entity.Notification;
import org.example.notificationservice.repository.NotificationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationRestController {

    private final NotificationRepository notificationRepository;

    @GetMapping("/my")
    @PreAuthorize("hasRole('CLIENT')")
    public List<Notification> getMyNotifications(Authentication authentication) {
        Jwt jwt = (Jwt) authentication.getPrincipal();
        String clientId = jwt.getClaimAsString("preferred_username");
        return notificationRepository.findByClientIdOrderByCreatedAtDesc(clientId);
    }

    @GetMapping("/my/unread-count")
    @PreAuthorize("hasRole('CLIENT')")
    public Map<String, Long> getUnreadCount(Authentication authentication) {
        Jwt jwt = (Jwt) authentication.getPrincipal();
        String clientId = jwt.getClaimAsString("preferred_username");
        return Map.of("count", notificationRepository.countByClientIdAndReadFlagFalse(clientId));
    }

    @PostMapping("/{id}/read")
    @PreAuthorize("hasRole('CLIENT')")
    public Notification markAsRead(@PathVariable Long id, Authentication authentication) {
        Jwt jwt = (Jwt) authentication.getPrincipal();
        String clientId = jwt.getClaimAsString("preferred_username");

        Notification notification = notificationRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification introuvable"));

        if (!notification.getClientId().equals(clientId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé : cette notification ne vous appartient pas.");
        }

        notification.setReadFlag(true);
        return notificationRepository.save(notification);
    }

    @GetMapping
    @PreAuthorize("hasRole('CONSEILLER')")
    public List<Notification> getAllNotifications() {
        return notificationRepository.findAllByOrderByCreatedAtDesc();
    }
}
