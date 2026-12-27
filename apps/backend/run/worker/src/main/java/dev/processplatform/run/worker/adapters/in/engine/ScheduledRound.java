package dev.processplatform.run.worker.adapters.in.engine;

import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import dev.processplatform.outbox.MessageSpan;
import dev.processplatform.outbox.Messages;

/**
 * Uma rodada de agenda do Temporal dentro do span dela,
 * {@code process <agenda>}, sem link, porque nenhum fato a causa (ADR 0055): o
 * que ela chama por HTTP, grava e sinaliza fica no trace da rodada. O disparo de
 * um Início por tempo é uma rodada destas.
 *
 * <p>
 * WHY: o span nasce na atividade, e não no workflow da agenda, porque o replay o
 * repetiria, e o Temporal inicia esse workflow sem contexto de trace. O do
 * Início por tempo carrega o da ativação do vínculo a cada histórico, e a rodada
 * sem pai o deixa: um trace não junta as ocorrências de meses.
 */
final class ScheduledRound {

  private static final Messages SCHEDULES = Messages
      .withSchemasAndCommands(Set.of(ReconcilerWorkflow.SCHEDULE_ID,
          MigrationReconcileWorkflow.SCHEDULE_ID,
          MessageExpiryWorkflow.SCHEDULE_ID, TimerStartWorkflow.ROUND));

  private ScheduledRound() {
  }

  static <T> T traced(String schedule, Supplier<T> round) {
    try (MessageSpan span = MessageSpan.process(schedule, Optional.empty(),
        SCHEDULES)) {
      return ran(round, span);
    }
  }

  private static <T> T ran(Supplier<T> round, MessageSpan span) {
    try {
      return round.get();
    } catch (RuntimeException failure) {
      span.failed(failure);
      throw failure;
    }
  }
}
