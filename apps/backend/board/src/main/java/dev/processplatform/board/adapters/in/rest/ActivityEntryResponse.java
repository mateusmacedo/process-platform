package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.board.core.domain.model.CardActivity;
import dev.processplatform.board.core.domain.model.ChainLink;

/**
 * NOTE: um registro do histórico do cartão, como o fato foi gravado:
 * {@code type} é o tipo do fato ({@code card.moved.v1}), {@code occurredAt},
 * o instante em ISO-8601, e {@code actor}, o ID interno da pessoa ou
 * {@code system}, quando quem agiu foi uma regra do quadro.
 * {@code correlationId} é o pedido que originou a cadeia, e
 * {@code causationId}, o que causou o fato: a chave de idempotência do pedido
 * da pessoa ou o {@code eventId} do fato que acionou a regra ({@code null} no
 * registro gravado antes dela). {@code body} traz os campos do fato, que o
 * serviço devolve sem ler; a frase de cada tipo é do painel. {@code automation}
 * é a automação que fez o fato, com o {@code id} e o {@code name} dela (ADR
 * 0047); a chave sai só quando houve uma, e o fato de pessoa não a traz.
 */
public record ActivityEntryResponse(String eventId, String type,
    String occurredAt, String actor, String correlationId,
    @Schema(nullable = true) String causationId, JsonNode body,
    @JsonInclude(JsonInclude.Include.NON_NULL) ActivityAutomation automation) {

  static ActivityEntryResponse of(CardActivity activity) {
    return new ActivityEntryResponse(activity.eventId(), activity.type(),
        activity.occurredAt().toString(), activity.actor(),
        activity.correlationId(), activity.causationId().orElse(null),
        RawJson.read(activity.body()),
        activity.automation().map(ActivityAutomation::of).orElse(null));
  }

  public record ActivityAutomation(String id, String name) {

    static ActivityAutomation of(ChainLink link) {
      return new ActivityAutomation(link.automationId(),
          link.automationName());
    }
  }
}
