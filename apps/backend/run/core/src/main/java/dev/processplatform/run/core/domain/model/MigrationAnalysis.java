package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A análise de um plano de migração: o veredito de cada execução, com a
 * revisão que foi analisada. A migração recusa um veredito cuja revisão não
 * é a da execução agora.
 *
 * <p>
 * NOTE: {@code note} traz o motivo quando a análise falha, ou o aviso quando o
 * teto de execuções corta a varredura; a análise continua {@code DONE} nesse
 * segundo caso, com as execuções que coube analisar.
 */
public record MigrationAnalysis(MigrationAnalysisId id, MigrationPlanId plan,
    Status status, List<Entry> entries, Optional<String> note,
    Revision revision, Instant at) {

  public enum Status {
    RUNNING,
    DONE,
    FAILED
  }

  /** O veredito de uma execução e a revisão em que ela foi analisada. */
  public record Entry(RunId run, Revision analysedRevision,
      RunMigrationVerdict verdict, Optional<CardId> card,
      Optional<String> stepRef) {

    public Entry {
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(analysedRevision, "analysedRevision");
      Objects.requireNonNull(verdict, "verdict");
      Objects.requireNonNull(card, "card");
      Objects.requireNonNull(stepRef, "stepRef");
    }

    /** A entrada sem ficha de espera: o cartão e o passo ficam vazios. */
    public Entry(RunId run, Revision analysedRevision,
        RunMigrationVerdict verdict) {
      this(run, analysedRevision, verdict, Optional.empty(), Optional.empty());
    }
  }

  /** Análise sem nota, a forma usada antes da falha e do corte terem motivo. */
  public MigrationAnalysis(MigrationAnalysisId id, MigrationPlanId plan,
      Status status, List<Entry> entries, Revision revision, Instant at) {
    this(id, plan, status, entries, Optional.empty(), revision, at);
  }

  public MigrationAnalysis {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(plan, "plan");
    Objects.requireNonNull(status, "status");
    entries = List.copyOf(entries);
    Objects.requireNonNull(note, "note");
    Objects.requireNonNull(revision, "revision");
    Objects.requireNonNull(at, "at");
  }

  /** A análise nova, sem veredito, antes da primeira gravação. */
  public static MigrationAnalysis start(MigrationAnalysisId id,
      MigrationPlanId plan, Instant at) {
    return new MigrationAnalysis(id, plan, Status.RUNNING, List.of(),
        Optional.empty(), Revision.unsaved(), at);
  }

  /** O veredito da execução, se a análise chegou a ela. */
  public Optional<Entry> entryOf(RunId run) {
    return entries.stream()
        .filter(entry -> entry.run().equals(run))
        .findFirst();
  }

  /** Conclui a análise com os vereditos; a revisão sobe a cada gravação. */
  public MigrationAnalysis finish(List<Entry> verdicts, Optional<String> note,
      Instant at) {
    return new MigrationAnalysis(id, plan, Status.DONE, verdicts, note,
        revision.next(), at);
  }

  /** Encerra a análise sem vereditos, com o motivo da falha. */
  public MigrationAnalysis fail(String reason, Instant at) {
    return new MigrationAnalysis(id, plan, Status.FAILED, List.of(),
        Optional.of(reason), revision.next(), at);
  }
}
