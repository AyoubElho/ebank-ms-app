package org.example.creditservice.ws;

import lombok.RequiredArgsConstructor;
import org.example.creditservice.entity.TelegramLink;
import org.example.creditservice.service.TelegramLinkService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/internal/telegram-link")
@RequiredArgsConstructor
public class InternalTelegramController {

    private final TelegramLinkService telegramLinkService;

    @PostMapping("/bind")
    public ResponseEntity<Map<String, Object>> bind(@RequestBody Map<String, Object> body) {
        String code = body.get("code") != null ? body.get("code").toString() : null;
        Long chatId = body.get("telegramChatId") != null ? Long.valueOf(body.get("telegramChatId").toString()) : null;
        TelegramLink saved = telegramLinkService.linkByCode(code, chatId);
        return ResponseEntity.ok(Map.of(
                "linked", true,
                "clientId", saved.getClientId(),
                "clientEmail", saved.getClientEmail() != null ? saved.getClientEmail() : "",
                "telegramChatId", saved.getTelegramChatId()
        ));
    }
}
