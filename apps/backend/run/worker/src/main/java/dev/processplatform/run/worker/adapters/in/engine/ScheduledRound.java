package dev.processplatform.run.worker.adapters.in.engine;

import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import dev.processplatform.outbox.MessageSpan;
import dev.processplatform.outbox.Messages;

/**
 * Uma rodada de agenda do Temporal dentro do span dela,
 * {@code process <agenda>}, sem link, porque nenhum fato a causa (ADR 0055): o
 * que ela chama por HTTP, grava e sinaliza fica no trace da rodada.
 *
 * <p>
 * WHY: o span nasce na atividade, e não no workflow da agenda, porque o replay o
 * repetiria, e o Temporal inicia esse workflow sem contexto de trace.
 */
final class ScheduledRound {

  private static final Messages SCHEDULES = Messages
      .withSchemasAndCommands(Set.of(ReconcilerWorkflow.SCHEDULE_ID,
          MigrationReconcileWorkflow.SCHEDULE_ID,
          MessageExpiryWorkflow.SCHEDULE_ID));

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
