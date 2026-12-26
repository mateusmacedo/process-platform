package dev.processplatform.run.worker.adapters.in.queue;

import dev.processplatform.run.core.domain.model.AdHocVerdict;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.SignalVerdict;

/**
 * O que uma mensagem da {@code run-inbox} deixou, em {@code chave=valor}, no fim
 * da linha dela.
 *
 * <p>
 * NOTE: só ids, nomes do processo e códigos de motivo; o valor de um campo e a
 * frase de quem decidiu nunca.
 */
final class HandledMessage {

  private HandledMessage() {
  }

  /** Se o motor recebeu o pedido; falso é o que a execução já não esperava. */
  static String delivered(boolean delivered) {
    return "delivered=" + delivered;
  }

  /** O pedido que o motor recusou de vez, com o motivo. */
  static String refused(String reason) {
    return delivered(false) + " reason=" + reason;
  }

  /** Se a execução aceitou o sinal. */
  static String ofSignal(SignalVerdict verdict) {
    return switch (verdict) {
      case SignalVerdict.Accepted accepted -> delivered(true);
      case SignalVerdict.Rejected(SignalVerdict.Rejected.Reason reason) ->
        refused(reason.value());
    };
  }

  /** Se a execução aceitou o pedido sobre a tarefa avulsa. */
  static String ofAdHoc(AdHocVerdict verdict) {
    return switch (verdict) {
      case AdHocVerdict.Accepted accepted -> delivered(true);
      case AdHocVerdict.Rejected(AdHocVerdict.Rejected.Reason reason) ->
        refused(reason.value());
    };
  }

  static String ofMilestone(boolean delivered, String milestone) {
    return delivered(delivered) + " milestone=" + milestone;
  }

  /**
   * Até onde a migração andou nesta entrega. NOTE: a execução vai no texto,
   * porque a resposta do {@code board} a cita em {@code fromRunId}, que não é
   * chave do log.
   */
  static String ofMigration(MigrationRecord migration) {
    return "planId=" + migration.plan().value() + " run="
        + migration.run().value() + " stage=" + migration.stage();
  }
}
