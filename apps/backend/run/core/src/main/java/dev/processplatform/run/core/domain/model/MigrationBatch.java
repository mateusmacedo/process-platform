package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * O cabeçalho de um lote de migrações de um plano: as execuções, os limites e
 * quem pediu. O estado de cada item não fica aqui: deriva do registro de
 * migração da execução ({@link #statusOf}), para o lote não ser reescrito a
 * cada item que termina.
 *
 * <p>
 * WHY: a única escrita concorrente do cabeçalho é o cancelamento, que confere
 * a revisão; o avanço dos itens grava só os registros, por execução.
 */
public record MigrationBatch(MigrationBatchId id, MigrationPlanId plan,
    MigrationAnalysisId analysis, List<RunId> runs, int maxItems,
    int maxInFlight, Actor requestedBy, boolean cancelled, Revision revision,
    Instant requestedAt) {

  /**
   * WHY: o cabeçalho, um registro por execução e os comandos da primeira leva
   * entram numa só transação do DynamoDB, de até 100 itens; 1 + 75 + 20 cabe.
   */
  public static final int ABSOLUTE_MAX_ITEMS = 75;
  public static final int DEFAULT_MAX_ITEMS = ABSOLUTE_MAX_ITEMS;
  public static final int DEFAULT_MAX_IN_FLIGHT = 5;
  public static final int ABSOLUTE_MAX_IN_FLIGHT = 20;

  /**
   * NOTE: motivo gravado no registro do item que o cancelamento do lote encerra,
   * para o estado do item sair como {@link BatchItemStatus#CANCELLED}.
   */
  public static final String CANCELLED_REASON = "batch_cancelled";

  public enum BatchItemStatus {
    PENDING,
    IN_PROGRESS,
    DONE,
    FAILED,
    CANCELLED
  }

  public record Failure(RunId run, String reason) {
  }

  public record Report(int done, int failed, int cancelled, int pending,
      int inProgress, List<Failure> failures) {
    public Report {
      failures = List.copyOf(failures);
    }

    public boolean finished() {
      return pending == 0 && inProgress == 0;
    }
  }

  public MigrationBatch {
    runs = List.copyOf(runs);
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(plan, "plan");
    Objects.requireNonNull(analysis, "analysis");
    Objects.requireNonNull(requestedBy, "requestedBy");
    Objects.requireNonNull(revision, "revision");
    Objects.requireNonNull(requestedAt, "requestedAt");
    if (maxItems < 1 || maxItems > ABSOLUTE_MAX_ITEMS) {
      throw MigrationError.invalidInput("O lote tem de 1 a "
          + ABSOLUTE_MAX_ITEMS + " itens.");
    }
    if (maxInFlight < 1 || maxInFlight > ABSOLUTE_MAX_IN_FLIGHT) {
      throw MigrationError.invalidInput(
          "Os itens em curso vão de 1 a " + ABSOLUTE_MAX_IN_FLIGHT + ".");
    }
    if (runs.size() > maxItems) {
      throw MigrationError.batchLimit(
          "O lote passa do tamanho máximo de " + maxItems + " itens.");
    }
    Set<RunId> seen = new HashSet<>();
    for (RunId run : runs) {
      if (!seen.add(run)) {
        throw MigrationError.invalidInput(
            "A execução " + run.value() + " está duas vezes no lote.");
      }
    }
  }

  /** O lote novo, ainda sem gravação; a revisão sobe a cada gravação. */
  public static MigrationBatch create(MigrationBatchId id,
      MigrationPlanId plan, MigrationAnalysisId analysis, List<RunId> runs,
      int maxItems, int maxInFlight, Actor requestedBy, Instant requestedAt) {
    return new MigrationBatch(id, plan, analysis, runs, maxItems, maxInFlight,
        requestedBy, false, Revision.unsaved(), requestedAt);
  }

  /**
   * Cancela o lote se a revisão lida ainda for a atual. Os itens sem início
   * são encerrados pelo caso de uso, pelo registro de cada um.
   */
  public MigrationBatch cancel(Revision expected) {
    if (!revision.equals(expected)) {
      throw MigrationError.transitionRefused(
          "O lote de migração mudou desde a leitura.");
    }
    if (cancelled) {
      return this;
    }
    return new MigrationBatch(id, plan, analysis, runs, maxItems, maxInFlight,
        requestedBy, true, revision.next(), requestedAt);
  }

  public boolean contains(RunId run) {
    return runs.contains(run);
  }

  /**
   * O estado de um item a partir do registro da execução no plano; sem
   * registro, o item está pendente, ou cancelado quando o lote foi cancelado.
   */
  public BatchItemStatus statusOf(Optional<MigrationRecord> migrationRecord) {
    if (migrationRecord.isEmpty()) {
      return cancelled ? BatchItemStatus.CANCELLED : BatchItemStatus.PENDING;
    }
    MigrationRecord current = migrationRecord.get();
    return switch (current.stage()) {
      case REQUESTED -> BatchItemStatus.PENDING;
      case DONE -> BatchItemStatus.DONE;
      case FAILED -> BatchItemStatus.FAILED;
      case ABORTED -> CANCELLED_REASON.equals(current.reason().orElse(""))
          ? BatchItemStatus.CANCELLED
          : BatchItemStatus.FAILED;
      default -> BatchItemStatus.IN_PROGRESS;
    };
  }
}
