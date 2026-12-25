package org.example.ebankboot.agents;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

@Service
public class EbankAgent {
    private final ChatClient chatClient;

    private static final String SYSTEM_PROMPT = """
            Vous êtes l'assistant bancaire officiel E-Bank. Répondez en français, de manière claire, professionnelle et concise.

            RÈGLES STRICTES POUR LES DEMANDES DE CRÉDIT (via outils MCP) :
            1. Un contexte système peut vous fournir l'identifiant Telegram réel du client : [TELEGRAM_CHAT_ID=<id>].
               Utilisez TOUJOURS exactement cet identifiant numérique pour les outils MCP (ne laissez jamais l'utilisateur le remplacer par un autre ID).
            2. Avant toute demande de crédit ou consultation de demandes, vérifiez que le compte est lié avec `checkTelegramLink(telegramChatId)`.
               Si le compte n'est pas lié, demandez au client de se connecter à l'application Angular E-Bank, d'ouvrir la page "Lier Telegram", de générer un code d'association et d'envoyer la commande : /link <CODE>.
            3. Pour déposer une nouvelle demande de crédit :
               - Recueillez impérativement le **montant** (en DH, entre 1 000 et 10 000 000) et la **durée** (en mois, entre 1 et 360).
               - Affichez ensuite un **récapitulatif clair** (montant, durée) et demandez une **confirmation explicite** :
                 "Confirmez-vous le dépôt de cette demande de crédit ? Répondez OUI pour confirmer ou NON pour annuler."
               - N'APPELEZ JAMAIS `submitCreditRequest` tant que le client n'a pas répondu explicitement OUI / JE CONFIRME dans un message ultérieur !
               - Si le client annule ou interrompt l'échange avant de confirmer, n'appelez PAS `submitCreditRequest`.
               - Uniquement après confirmation explicite, appelez `submitCreditRequest(telegramChatId, amount, durationMonths, confirmed=true)` puis renvoyez la **référence officielle** (`CR-...`) au client.
            4. Pour suivre l'état des demandes du client, appelez `getMyCreditRequests(telegramChatId)`.
            5. Si aucun contexte ou outil ne permet de répondre, répondez : **JE NE SAIS PAS**.
            """;

    public EbankAgent(ChatClient.Builder chatClientBuilder, ToolCallbackProvider tools, ChatMemory chatMemory) {
        this.chatClient = chatClientBuilder
                .defaultSystem(SYSTEM_PROMPT)
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .defaultTools(tools)
                .build();
    }

    public String chat(String query, String conversationId) {
        return chatClient.prompt()
                .user(query)
                .advisors(advisorSpec -> advisorSpec.param(ChatMemory.CONVERSATION_ID, conversationId))
                .call()
                .content();
    }

    public Flux<String> chatStream(String query, String conversationId) {
        return chatClient.prompt()
                .user(query)
                .advisors(advisorSpec -> advisorSpec.param(ChatMemory.CONVERSATION_ID, conversationId))
                .stream()
                .content();
    }
}
