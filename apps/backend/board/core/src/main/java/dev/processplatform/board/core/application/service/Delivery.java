package dev.processplatform.board.core.application.service;

import java.util.Objects;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.WorkspaceId;

/**
 * Uma mensagem que a fila de entrada do {@code board} entregou: o workspace, o
 * {@code eventId}, que é a chave de idempotência do comando de política
 * ({@code actor} {@code system}), e a correlação, que segue nos fatos
 * gravados. O recibo da chave descarta a mesma mensagem entregue de novo
 * (ADR 0032).
 */
public record Delivery(WorkspaceId workspace, IdempotencyKey eventId,
    String correlationId) {

  public Delivery {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(eventId, "eventId");
    Objects.requireNonNull(correlationId, "correlationId");
  }

  /** O contexto do comando de política, com o pedido que dá o hash. */
  CommandContext context(String request) {
    return new CommandRequest(eventId, request, correlationId)
        .by(Actor.system());
  }
}
