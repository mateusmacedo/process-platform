package dev.processplatform.integration.core.domain.model;

/**
 * O envio pronto para sair: o destino, o {@code webhook-id}, o instante, a
 * assinatura e o corpo. O adaptador só põe os cabeçalhos e a conexão.
 */
public record OutboundWebhook(WebhookUrl url, String messageId, long timestamp,
    String signature, String body) {
}
