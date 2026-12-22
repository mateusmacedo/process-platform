package dev.processplatform.task.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Um registro do histórico da tarefa (ADR 0045): um fato da tarefa como foi
 * gravado, com o mesmo {@code eventId} do evento da outbox, o autor (o ID da
 * pessoa ou {@code system}), o instante, a correlação, a causa e o corpo em
 * texto JSON, que o serviço devolve sem ler.
 */
public record TaskActivity(String eventId, String type, String actor,
    Instant occurredAt, String correlationId, String causationId,
    String body) {

  public TaskActivity {
    Objects.requireNonNull(eventId, "eventId");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(occurredAt, "occurredAt");
    Objects.requireNonNull(correlationId, "correlationId");
    Objects.requireNonNull(causationId, "causationId");
    Objects.requireNonNull(body, "body");
  }
}
