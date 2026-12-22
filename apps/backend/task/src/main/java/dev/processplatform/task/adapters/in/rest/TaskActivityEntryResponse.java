package dev.processplatform.task.adapters.in.rest;

import java.util.Map;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.task.core.domain.model.TaskActivity;

/**
 * NOTE: um registro do histórico da tarefa, como o fato foi gravado, no
 * formato do histórico do cartão: {@code type} é o tipo do fato
 * ({@code task.claimed.v1}), {@code occurredAt}, o instante em ISO-8601, e
 * {@code actor}, o ID interno da pessoa ou {@code system}.
 * {@code correlationId} é o pedido que originou a cadeia, e
 * {@code causationId}, o que causou o fato: a chave de idempotência do pedido
 * da pessoa ou o {@code eventId} da mensagem. {@code body} traz os campos do
 * fato, que o serviço devolve sem ler; a frase de cada tipo é do painel.
 */
public record TaskActivityEntryResponse(String eventId, String type,
    String occurredAt, String actor, String correlationId,
    String causationId,
    @Schema(
        description = "Os campos do fato, como foram gravados") Map<String, Object> body) {

  static TaskActivityEntryResponse of(TaskActivity activity) {
    return new TaskActivityEntryResponse(activity.eventId(), activity.type(),
        activity.occurredAt().toString(), activity.actor(),
        activity.correlationId(), activity.causationId(),
        RawJson.object(activity.body()));
  }
}
