package dev.processplatform.integration.core.domain.model;

import java.time.Instant;

import dev.processplatform.integration.core.IntegrationError;

/**
 * Uma entrega de evento a uma inscrição, com o estado da última tentativa
 * (ADR 0048). O id é o {@code webhook-id}, e ele não muda no reenvio. Guarda o
 * corpo do evento de origem ({@code data}), para que cada tentativa envie os
 * mesmos bytes, mesmo depois da janela do barramento.
 *
 * <p>
 * WHY: o reenvio reagenda a mesma entrega em vez de criar outra. O destinatário
 * reconhece a repetição pelo {@code webhook-id}, e a contagem de tentativas
 * fica no próprio registro.
 */
public record WebhookDelivery(DeliveryId id, WorkspaceId workspace,
    WebhookId webhook, String eventId, WebhookEvent eventType,
    Instant occurredAt, String data, DeliveryState state, int attempts,
    Integer lastStatusCode, String lastResponseSummary, String signature,
    Instant nextAttemptAt, Instant createdAt) {

  public static final int RESPONSE_SUMMARY_MAX = 256;

  public static WebhookDelivery pending(DeliveryId id, WorkspaceId workspace,
      WebhookId webhook, String eventId, WebhookEvent eventType,
      Instant occurredAt, String data, Instant now) {
    return new WebhookDelivery(id, workspace, webhook, eventId, eventType,
        occurredAt, data, DeliveryState.PENDING, 0, null, null, null, now,
        now);
  }

  public WebhookDelivery redeliver(Instant now) {
    if (state.isOpen()) {
      throw IntegrationError.deliveryInProgress();
    }
    return new WebhookDelivery(id, workspace, webhook, eventId, eventType,
        occurredAt, data, DeliveryState.PENDING, attempts, lastStatusCode,
        lastResponseSummary, signature, now, createdAt);
  }

  /**
   * A tentativa que começa: conta mais uma e segura a entrega até o fim do
   * prazo do arrendamento. A conta entra no registro antes do envio, para que
   * uma tentativa que morreu no meio conte.
   */
  public WebhookDelivery claimed(Instant leaseUntil) {
    return new WebhookDelivery(id, workspace, webhook, eventId, eventType,
        occurredAt, data, DeliveryState.IN_PROGRESS, attempts + 1,
        lastStatusCode, lastResponseSummary, signature, leaseUntil, createdAt);
  }

  /** A entrega reservada pela varredura, sem mudar o estado nem a conta. */
  public WebhookDelivery reserved(Instant leaseUntil) {
    return new WebhookDelivery(id, workspace, webhook, eventId, eventType,
        occurredAt, data, state, attempts, lastStatusCode,
        lastResponseSummary, signature, leaseUntil, createdAt);
  }

  public WebhookDelivery delivered(int status, String summary) {
    return finish(DeliveryState.DELIVERED, status, summary, null);
  }

  /** A tentativa falhou e a próxima sai no instante dado. */
  public WebhookDelivery retryAt(Instant at, Integer status, String summary) {
    return finish(DeliveryState.PENDING, status, summary, at);
  }

  /** A entrega acabou sem sucesso e sem retentativa. */
  public WebhookDelivery failed(Integer status, String summary) {
    return finish(DeliveryState.FAILED, status, summary, null);
  }

  private WebhookDelivery finish(DeliveryState next, Integer status,
      String summary, Instant at) {
    return new WebhookDelivery(id, workspace, webhook, eventId, eventType,
        occurredAt, data, next, attempts, status, summarize(summary),
        signature, at, createdAt);
  }

  /**
   * A resposta do destinatário, em texto simples e curto. Controles viram
   * espaço, e o resto passa do limite é cortado.
   *
   * <p>
   * WHY: o corpo inteiro da resposta não entra na entrega; o que a tela precisa
   * é o início, para entender a falha.
   */
  public static String summarize(String response) {
    if (response == null) {
      return null;
    }
    String plain = response.replaceAll("\\p{Cntrl}", " ").strip();
    if (plain.length() <= RESPONSE_SUMMARY_MAX) {
      return plain;
    }
    return plain.substring(0, RESPONSE_SUMMARY_MAX);
  }
}
