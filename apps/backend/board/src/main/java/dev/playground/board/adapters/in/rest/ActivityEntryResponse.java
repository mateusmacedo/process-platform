package dev.playground.board.adapters.in.rest;

import com.fasterxml.jackson.databind.JsonNode;
import dev.playground.board.core.domain.model.CardActivity;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * NOTE: um registro do histórico do cartão, como o fato foi gravado:
 * {@code type} é o tipo do fato ({@code card.moved.v1}), {@code occurredAt},
 * o instante em ISO-8601, e {@code actor}, o ID interno da pessoa ou
 * {@code system}, quando quem agiu foi uma regra do quadro.
 * {@code correlationId} é o pedido que originou a cadeia, e
 * {@code causationId}, o que causou o fato: a chave de idempotência do pedido
 * da pessoa ou o {@code eventId} do fato que acionou a regra ({@code null} no
 * registro gravado antes dela). {@code body} traz os campos do fato, que o
 * serviço devolve sem ler; a frase de cada tipo é do painel.
 */
public record ActivityEntryResponse(String eventId, String type,
    String occurredAt, String actor, String correlationId,
    @Schema(nullable = true) String causationId, JsonNode body) {

  static ActivityEntryResponse of(CardActivity activity) {
    return new ActivityEntryResponse(activity.eventId(), activity.type(),
        activity.occurredAt().toString(), activity.actor(),
        activity.correlationId(), activity.causationId().orElse(null),
        RawJson.read(activity.body()));
  }
}
