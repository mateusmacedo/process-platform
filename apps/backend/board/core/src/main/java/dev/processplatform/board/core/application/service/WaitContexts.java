package dev.processplatform.board.core.application.service;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.CapacityWait;
import dev.processplatform.board.core.domain.model.CardMilestones;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.IdempotencyKey;

/**
 * O contexto das gravações que o {@code board} faz sozinho sobre uma espera
 * por vaga (admissão, recusa e vencimento): {@code actor} {@code system} e a
 * causa e a correlação do pedido que abriu a espera; cada resposta ao
 * {@code run} leva as do próprio pedido ({@code Occurrence#causation}).
 *
 * <p>
 * WHY: a chave de idempotência não pode ser o {@code eventId} do pedido, que
 * já tem o recibo do {@link ApplyMilestone} que criou a espera; ela é a do
 * desfecho daquela espera ({@code purpose}), com o cartão e o instante da
 * chegada, únicos por entrada na fila.
 */
final class WaitContexts {

  static final String ADMISSION = "capacity-admission";
  static final String EXPIRY = "capacity-expiry";

  private WaitContexts() {
  }

  static CommandContext of(String purpose, CapacityWait wait) {
    String key = purpose + ":" + wait.card().value() + ":"
        + wait.since().toEpochMilli();
    CardMilestones.Request opening = wait.opening();
    return new CommandContext(Actor.system(), new IdempotencyKey(key), key,
        opening.correlationId(), opening.eventId().value());
  }
}
