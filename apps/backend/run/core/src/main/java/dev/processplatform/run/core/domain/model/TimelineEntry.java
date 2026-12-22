package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Um registro da linha do tempo da execução: o fato como a gravação o
 * guardou, na mesma transação da mudança (ADR 0032).
 *
 * <p>
 * NOTE: {@code actor} é o autor como os fatos o registram, o ID interno da
 * pessoa ou {@code system}; {@code correlationId} é o pedido que originou a
 * cadeia, e {@code causationId}, o que causou o fato: a chave de idempotência
 * do pedido da pessoa, o {@code eventId} da mensagem consumida ou a chave do
 * passo do workflow. {@code body} é o corpo do fato em texto JSON, o mesmo da
 * outbox, que o serviço devolve sem ler.
 */
public record TimelineEntry(String eventId, String type, String actor,
    Instant occurredAt, String correlationId, String causationId,
    String body) {

  public TimelineEntry {
    Objects.requireNonNull(eventId, "eventId");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(occurredAt, "occurredAt");
    Objects.requireNonNull(correlationId, "correlationId");
    Objects.requireNonNull(causationId, "causationId");
    Objects.requireNonNull(body, "body");
  }
}
