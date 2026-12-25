package org.example.ebankboot.telegram;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.ebankboot.agents.EbankAgent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.client.okhttp.OkHttpTelegramClient;
import org.telegram.telegrambots.longpolling.interfaces.LongPollingUpdateConsumer;
import org.telegram.telegrambots.longpolling.starter.SpringLongPollingBot;
import org.telegram.telegrambots.longpolling.util.LongPollingSingleThreadUpdateConsumer;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

@Component
@ConditionalOnExpression("'${telegram.bot.token:}'.matches('^[0-9]+:.*')")
public class TelegramBot implements SpringLongPollingBot, LongPollingSingleThreadUpdateConsumer {

    private static final Logger log = LoggerFactory.getLogger(TelegramBot.class);

    private final String botToken;
    private final String creditServiceUrl;
    private final String internalMcpKey;
    private final EbankAgent ebankAgent;
    private final TelegramClient telegramClient;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public TelegramBot(
            @Value("${telegram.bot.token:}") String botToken,
            @Value("${app.credit-service.url:http://localhost:8088}") String creditServiceUrl,
            @Value("${app.internal.mcp-key:ebank-internal-mcp-secret-2026}") String internalMcpKey,
            EbankAgent ebankAgent,
            ObjectMapper objectMapper
    ) {
        this.botToken = botToken;
        this.creditServiceUrl = creditServiceUrl;
        this.internalMcpKey = internalMcpKey;
        this.ebankAgent = ebankAgent;
        this.objectMapper = objectMapper;
        this.telegramClient = new OkHttpTelegramClient(botToken);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    @Override
    public String getBotToken() {
        return botToken;
    }

    @Override
    public LongPollingUpdateConsumer getUpdatesConsumer() {
        return this;
    }

    @Override
    public void consume(Update update) {
        if (!update.hasMessage() || !update.getMessage().hasText()) {
            return;
        }

        String messageText = update.getMessage().getText().trim();
        long chatId = update.getMessage().getChatId();
        log.info("Received Telegram message from chatId {}: {}", chatId, messageText);

        try {
            // Deterministic /start help command
            if (messageText.equalsIgnoreCase("/start")) {
                sendText(chatId, """
                        Bienvenue sur l'assistant E-Bank !
                        Pour associer votre compte Telegram à votre espace E-Bank :
                        1. Connectez-vous sur l'application Angular E-Bank.
                        2. Ouvrez "Lier Telegram" et générez un code.
                        3. Envoyez ici : /link EBK-XXXXXX

                        Une fois lié, vous pouvez déposer une demande de crédit (ex: "Je veux un crédit de 50000 DH sur 24 mois") ou consulter le statut de vos demandes ("Mes demandes de crédit").""");
                return;
            }

            // Deterministic /link <code> command (verifies code directly with credit-service)
            if (messageText.toLowerCase().startsWith("/link")) {
                String[] parts = messageText.split("\\s+");
                if (parts.length < 2) {
                    sendText(chatId, "Usage : /link EBK-XXXXXX\nGénérez un code depuis votre espace Angular (page Lier Telegram).");
                    return;
                }
                handleLinkCommand(chatId, parts[1].trim());
                return;
            }

            // Inject trusted real Telegram chatId so the agent uses the verified sender identity
            String enrichedQuery = String.format("[TELEGRAM_CHAT_ID=%d]\n%s", chatId, messageText);
            String response = ebankAgent.chat(enrichedQuery, "tg-" + chatId);
            sendText(chatId, response != null ? response : "Désolé, aucune réponse générée.");
        } catch (Exception e) {
            log.error("Error processing Telegram update for chatId {}", chatId, e);
            sendText(chatId, "Le service est temporairement indisponible. Veuillez réessayer dans quelques instants.");
        }
    }

    private void handleLinkCommand(long chatId, String code) {
        try {
            String body = objectMapper.writeValueAsString(Map.of(
                    "code", code,
                    "telegramChatId", chatId
            ));
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(creditServiceUrl + "/internal/telegram-link/bind"))
                    .header("Content-Type", "application/json")
                    .header("X-Internal-Service-Key", internalMcpKey)
                    .timeout(Duration.ofSeconds(15))
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                JsonNode node = objectMapper.readTree(response.body());
                String clientId = node.path("clientId").asText();
                String email = node.path("clientEmail").asText();
                sendText(chatId, String.format(
                        "Votre compte Telegram est maintenant associé à votre identité E-Bank : %s (%s).\n" +
                        "Vous pouvez désormais déposer une demande de crédit ou suivre vos demandes.",
                        clientId, email));
            } else {
                JsonNode node = objectMapper.readTree(response.body());
                String msg = node.path("message").asText("Code d'association invalide ou expiré.");
                sendText(chatId, "Échec de l'association : " + msg);
            }
        } catch (Exception e) {
            log.error("Failed to call credit-service /internal/telegram-link/bind for chatId {}", chatId, e);
            sendText(chatId, "Impossible de contacter le service de crédit pour le moment. Réessayez plus tard.");
        }
    }

    private void sendText(long chatId, String text) {
        try {
            SendMessage message = SendMessage.builder()
                    .chatId(chatId)
                    .text(text)
                    .build();
            telegramClient.execute(message);
        } catch (TelegramApiException e) {
            log.error("Telegram API error while sending message to chatId {}", chatId, e);
        }
    }
}
