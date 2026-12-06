package dev.playground.board.core.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Um registro do histórico do cartão: o fato de cartão como a projeção síncrona
 * o gravou (ADR 0037).
 *
 * <p>
 * NOTE: {@code actor} é o autor como os fatos o registram, o ID interno da
 * pessoa ou {@code system}; {@code correlationId} é o pedido que originou a
 * cadeia, e {@code causationId}, o que causou este fato: a chave de
 * idempotência do comando de uma pessoa ou o {@code eventId} do fato que
 * acionou uma política. O registro gravado antes da causa entrar no histórico
 * não a tem. {@code body} é o corpo do fato em texto JSON, que o serviço
 * devolve sem ler.
 */
public record CardActivity(String eventId, String type, String actor,
    Instant occurredAt, String correlationId, Optional<String> causationId,
    String body) {

  public CardActivity {
    Objects.requireNonNull(eventId, "eventId");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(occurredAt, "occurredAt");
    Objects.requireNonNull(correlationId, "correlationId");
    Objects.requireNonNull(causationId, "causationId");
    Objects.requireNonNull(body, "body");
  }
}
