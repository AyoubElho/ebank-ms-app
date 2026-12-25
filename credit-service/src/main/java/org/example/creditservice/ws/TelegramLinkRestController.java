package org.example.creditservice.ws;

import lombok.RequiredArgsConstructor;
import org.example.creditservice.dto.TelegramLinkStatusDto;
import org.example.creditservice.service.TelegramLinkService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/telegram-link")
@RequiredArgsConstructor
public class TelegramLinkRestController {

    private final TelegramLinkService telegramLinkService;

    @PostMapping("/code")
    @PreAuthorize("hasRole('CLIENT')")
    public TelegramLinkStatusDto generateCode(Authentication authentication) {
        Jwt jwt = (Jwt) authentication.getPrincipal();
        return telegramLinkService.generateLinkCode(
                jwt.getClaimAsString("preferred_username"),
                jwt.getClaimAsString("email")
        );
    }

    @GetMapping("/status")
    @PreAuthorize("hasRole('CLIENT')")
    public TelegramLinkStatusDto getStatus(Authentication authentication) {
        Jwt jwt = (Jwt) authentication.getPrincipal();
        return telegramLinkService.getStatus(jwt.getClaimAsString("preferred_username"));
    }

    @DeleteMapping
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<Void> unlink(Authentication authentication) {
        Jwt jwt = (Jwt) authentication.getPrincipal();
        telegramLinkService.unlink(jwt.getClaimAsString("preferred_username"));
        return ResponseEntity.noContent().build();
    }
}
