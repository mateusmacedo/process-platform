package dev.processplatform.run.adapters.in.rest;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.run.core.domain.model.TimelineEntry;

/**
 * NOTE: um registro da linha do tempo da execução, como o fato foi gravado:
 * {@code type} é o tipo do fato ({@code run.paused.v1}), {@code occurredAt},
 * o instante em ISO-8601, e {@code actor}, o ID interno da pessoa ou
 * {@code system}, quando quem agiu foi o motor ou outro serviço.
 * {@code correlationId} é o pedido que originou a cadeia, e
 * {@code causationId}, o que causou o fato: a chave de idempotência do pedido
 * da pessoa, o {@code eventId} da mensagem consumida ou a chave do passo do
 * workflow. {@code body} traz os campos do fato, que o serviço devolve sem
 * ler; a frase de cada tipo é do painel.
 */
public record TimelineEntryResponse(String eventId, String type,
    String occurredAt, String actor, String correlationId,
    String causationId, JsonNode body) {

  static TimelineEntryResponse of(TimelineEntry entry) {
    return new TimelineEntryResponse(entry.eventId(), entry.type(),
        entry.occurredAt().toString(), entry.actor(), entry.correlationId(),
        entry.causationId(), RawJson.read(entry.body()));
  }
}
