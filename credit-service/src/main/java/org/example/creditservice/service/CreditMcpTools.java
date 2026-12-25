package org.example.creditservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.creditservice.dto.CreditResponseDto;
import org.example.creditservice.entity.SubmissionChannel;
import org.example.creditservice.entity.TelegramLink;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class CreditMcpTools {

    private final TelegramLinkService telegramLinkService;
    private final CreditRequestService creditRequestService;

    @McpTool(description = "Vérifie si un identifiant de chat Telegram est déjà associé à un compte E-Bank authentifié.")
    public String checkTelegramLink(
            @McpToolParam(description = "Identifiant numérique du chat Telegram (fourni dans le contexte système)") Long telegramChatId
    ) {
        Optional<TelegramLink> link = telegramLinkService.findByTelegramChatId(telegramChatId);
        if (link.isEmpty()) {
            return "NON_LIE: Ce compte Telegram n'est pas encore associé à un compte E-Bank. " +
                    "Demandez au client de se connecter sur Angular, d'ouvrir la page 'Lier Telegram', " +
                    "de générer un code et d'envoyer /link <CODE>.";
        }
        TelegramLink l = link.get();
        return String.format("LIE: Compte E-Bank vérifié (clientId=%s, email=%s).", l.getClientId(), l.getClientEmail());
    }

    @McpTool(description = "Associe un compte Telegram à une identité E-Bank grâce au code unique généré depuis Angular.")
    public String linkTelegramAccount(
            @McpToolParam(description = "Code d'association unique généré dans Angular (ex: EBK-123456)") String code,
            @McpToolParam(description = "Identifiant numérique du chat Telegram (fourni dans le contexte système)") Long telegramChatId
    ) {
        try {
            TelegramLink saved = telegramLinkService.linkByCode(code, telegramChatId);
            return String.format("SUCCES: Votre compte Telegram est désormais lié au compte E-Bank '%s' (%s).",
                    saved.getClientId(), saved.getClientEmail());
        } catch (Exception e) {
            return "ERREUR: " + e.getMessage();
        }
    }

    @McpTool(description = "Enregistre une demande de crédit au nom du client Telegram vérifié. " +
            "Ne doit être appelé QU'APRÈS récapitulatif et confirmation explicite du client (confirmed=true).")
    public String submitCreditRequest(
            @McpToolParam(description = "Identifiant numérique du chat Telegram (fourni dans le contexte système)") Long telegramChatId,
            @McpToolParam(description = "Montant du crédit en DH (entre 1000 et 10000000)") BigDecimal amount,
            @McpToolParam(description = "Durée du crédit en mois (entre 1 et 360)") Integer durationMonths,
            @McpToolParam(description = "Doit être true uniquement après confirmation explicite du client") Boolean confirmed
    ) {
        if (!Boolean.TRUE.equals(confirmed)) {
            return "ANNULE: La demande n'a pas été enregistrée car la confirmation explicite du client est obligatoire.";
        }
        Optional<TelegramLink> link = telegramLinkService.findByTelegramChatId(telegramChatId);
        if (link.isEmpty()) {
            return "NON_LIE: Impossible de déposer une demande. Veuillez d'abord lier votre compte Telegram depuis Angular.";
        }
        try {
            TelegramLink l = link.get();
            CreditResponseDto created = creditRequestService.createRequest(
                    l.getClientId(),
                    l.getClientEmail(),
                    amount,
                    durationMonths,
                    SubmissionChannel.TELEGRAM
            );
            return String.format(
                    "SUCCES: Votre demande de crédit a été enregistrée.\n" +
                    "- Référence : %s\n" +
                    "- Montant : %s DH\n" +
                    "- Durée : %d mois\n" +
                    "- Statut : %s\n" +
                    "- Canal : %s",
                    created.reference(),
                    created.amount(),
                    created.durationMonths(),
                    created.status(),
                    created.channel()
            );
        } catch (Exception e) {
            return "ERREUR: " + e.getMessage();
        }
    }

    @McpTool(description = "Consulte la liste et le statut des demandes de crédit appartenant uniquement au client Telegram lié.")
    public String getMyCreditRequests(
            @McpToolParam(description = "Identifiant numérique du chat Telegram (fourni dans le contexte système)") Long telegramChatId
    ) {
        Optional<TelegramLink> link = telegramLinkService.findByTelegramChatId(telegramChatId);
        if (link.isEmpty()) {
            return "NON_LIE: Veuillez d'abord associer votre compte Telegram depuis votre espace Angular.";
        }
        List<CreditResponseDto> requests = creditRequestService.findByClient(link.get().getClientId());
        if (requests.isEmpty()) {
            return "Vous n'avez aucune demande de crédit enregistrée pour le moment.";
        }
        StringBuilder sb = new StringBuilder("Voici vos demandes de crédit :\n");
        for (CreditResponseDto cr : requests) {
            sb.append(String.format("- %s | %s DH / %d mois | Statut : %s | Canal : %s%s\n",
                    cr.reference(),
                    cr.amount(),
                    cr.durationMonths(),
                    cr.status(),
                    cr.channel(),
                    cr.motif() != null ? " | Motif : " + cr.motif() : ""));
        }
        return sb.toString();
    }
}
