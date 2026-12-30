package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.ResumeEntry;

/**
 * O registro da migração de uma execução: a antiga, a nova que a substitui e
 * o passo em que a migração está. Um por par {@code (plano, execução)}.
 *
 * <p>
 * WHY: a chave é o plano e a execução, não o lote. Uma tentativa recusada
 * ({@code ABORTED}) é terminal para a troca; a pausa que ela deixou ainda é
 * desfeita pelo reconciliador, e {@code pausedByMigration} vai a falso quando
 * isso termina.
 */
public record MigrationRecord(MigrationPlanId plan,
    Optional<MigrationBatchId> batch,
    RunId run, RunId newRun, MigrationStage stage,
    Optional<ResumeEntry> resume, boolean pausedByMigration, Actor requestedBy,
    Optional<String> reason, Revision revision, Instant requestedAt,
    Instant updatedAt, Optional<Revision> analysedRevision,
    Optional<Revision> runRevision) {

  public MigrationRecord {
    Objects.requireNonNull(plan, "plan");
    Objects.requireNonNull(batch, "batch");
    Objects.requireNonNull(run, "run");
    Objects.requireNonNull(newRun, "newRun");
    Objects.requireNonNull(stage, "stage");
    Objects.requireNonNull(resume, "resume");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(analysedRevision, "analysedRevision");
    Objects.requireNonNull(runRevision, "runRevision");
    if (run.equals(newRun)) {
      throw MigrationError.invalidInput(
          "A execução nova precisa de um id diferente da antiga.");
    }
  }

  public MigrationRecord(MigrationPlanId plan, Optional<MigrationBatchId> batch,
      RunId run, RunId newRun, MigrationStage stage,
      Optional<ResumeEntry> resume, boolean pausedByMigration,
      Actor requestedBy, Optional<String> reason, Revision revision,
      Instant requestedAt, Instant updatedAt) {
    this(plan, batch, run, newRun, stage, resume, pausedByMigration,
        requestedBy, reason, revision, requestedAt, updatedAt, Optional.empty(),
        Optional.empty());
  }

  /** Um registro novo, no passo {@code REQUESTED}. */
  public static MigrationRecord request(MigrationPlanId plan,
      Optional<MigrationBatchId> batch, RunId run, RunId newRun,
      boolean pausedByMigration, Actor requestedBy, Instant at) {
    return request(plan, batch, run, newRun, pausedByMigration, requestedBy, at,
        Optional.empty());
  }

  /**
   * Um registro novo que guarda a revisão da execução que a análise viu; a
   * migração recusa se a execução mudou desde então.
   */
  public static MigrationRecord request(MigrationPlanId plan,
      Optional<MigrationBatchId> batch, RunId run, RunId newRun,
      boolean pausedByMigration, Actor requestedBy, Instant at,
      Optional<Revision> analysedRevision) {
    return new MigrationRecord(plan, batch, run, newRun,
        MigrationStage.REQUESTED, Optional.empty(), pausedByMigration,
        requestedBy, Optional.empty(), Revision.unsaved(), at, at,
        analysedRevision, Optional.empty());
  }

  /**
   * Leva o registro ao passo {@code PREPARED} e grava a entrada de retomada.
   * Repetir com a mesma entrada não muda nada; com outra, recusa.
   */
  public MigrationRecord prepare(ResumeEntry entry, Instant at) {
    return prepare(entry, at, Optional.empty());
  }

  /**
   * Como {@link #prepare(ResumeEntry, Instant)}, e guarda a revisão da execução
   * depois do pedido {@code MIGRATE}: a troca só segue se ela não mudou.
   */
  public MigrationRecord prepare(ResumeEntry entry, Instant at,
      Optional<Revision> requestRevision) {
    if (stage == MigrationStage.PREPARED) {
      if (resume.isPresent() && resume.get().equals(entry)) {
        return this;
      }
      throw MigrationError.transitionRefused(
          "A entrada de retomada já foi gravada com outros dados.");
    }
    MigrationRecord moved = advance(MigrationStage.PREPARED, at);
    return new MigrationRecord(moved.plan, moved.batch, moved.run, moved.newRun,
        moved.stage, Optional.of(entry), moved.pausedByMigration,
        moved.requestedBy, moved.reason, moved.revision, moved.requestedAt,
        moved.updatedAt, moved.analysedRevision, requestRevision);
  }

  /**
   * Avança um passo do fluxo. Repetir o passo atual não faz nada; pular ou
   * voltar recusa; {@code ABORTED} e {@code FAILED} só valem antes do ponto
   * sem volta. Cada avanço soma uma revisão, e a gravação confere a anterior.
   */
  public MigrationRecord advance(MigrationStage next, Instant at) {
    Objects.requireNonNull(next, "next");
    if (next == stage) {
      return this;
    }
    if (stage.terminal()) {
      throw MigrationError.transitionRefused(
          "A migração já terminou em " + stage + ".");
    }
    if (next == MigrationStage.ABORTED || next == MigrationStage.FAILED) {
      if (!stage.beforeSwap()) {
        throw MigrationError.transitionRefused(
            "Depois da troca da reserva a migração só avança.");
      }
      return moveTo(next, at);
    }
    if (stage.isFlowStage() && next != stage.next()) {
      throw MigrationError.transitionRefused(
          "O passo " + next + " não vem depois de " + stage + ".");
    }
    return moveTo(next, at);
  }

  /** Termina a tentativa com o motivo que a análise ou o board deram. */
  public MigrationRecord end(MigrationStage terminal, String why, Instant at) {
    if (terminal != MigrationStage.ABORTED
        && terminal != MigrationStage.FAILED) {
      throw MigrationError.invalidInput(
          "Só ABORTED e FAILED encerram sem concluir: " + terminal + ".");
    }
    if (stage == terminal) {
      return this;
    }
    MigrationRecord moved = advance(terminal, at);
    return new MigrationRecord(moved.plan, moved.batch, moved.run, moved.newRun,
        moved.stage, moved.resume, moved.pausedByMigration, moved.requestedBy,
        Optional.of(why), moved.revision, moved.requestedAt, moved.updatedAt,
        moved.analysedRevision, moved.runRevision);
  }

  private static final String WORKSPACE_DELETED = "workspace_deleted";

  /**
   * Encerra como falha a tentativa cuja execução nova não pode nascer porque o
   * workspace foi excluído, mesmo depois do ponto sem volta: a exclusão não se
   * desfaz, e o registro não pode ser retomado para sempre.
   */
  public MigrationRecord abandonedByWorkspaceDeletion(Instant at) {
    if (stage.terminal()) {
      return this;
    }
    MigrationRecord moved = moveTo(MigrationStage.FAILED, at);
    return new MigrationRecord(moved.plan, moved.batch, moved.run, moved.newRun,
        moved.stage, moved.resume, moved.pausedByMigration, moved.requestedBy,
        Optional.of(WORKSPACE_DELETED), moved.revision, moved.requestedAt,
        moved.updatedAt, moved.analysedRevision, moved.runRevision);
  }

  public boolean failedByWorkspaceDeletion() {
    return stage == MigrationStage.FAILED
        && reason.filter(WORKSPACE_DELETED::equals).isPresent();
  }

  /**
   * Aborta sem pausa a desfazer: a execução pausada pelo outro registro segue
   * com a pausa dela, e esta tentativa não pede retomada.
   */
  public MigrationRecord abortedWithoutPause(String why, Instant at) {
    MigrationRecord moved = advance(MigrationStage.ABORTED, at);
    return new MigrationRecord(moved.plan, moved.batch, moved.run, moved.newRun,
        moved.stage, moved.resume, false, moved.requestedBy,
        Optional.of(why), moved.revision, moved.requestedAt, moved.updatedAt,
        moved.analysedRevision, moved.runRevision);
  }

  /**
   * Leva o registro ao passo {@code PAUSING} e marca se foi a migração que
   * pediu a pausa, porque só a pausa da migração é desfeita no aborto.
   */
  public MigrationRecord pausing(boolean byMigration, Instant at) {
    if (stage == MigrationStage.PAUSING) {
      return this;
    }
    MigrationRecord moved = advance(MigrationStage.PAUSING, at);
    return new MigrationRecord(moved.plan, moved.batch, moved.run, moved.newRun,
        moved.stage, moved.resume, byMigration, moved.requestedBy,
        moved.reason, moved.revision, moved.requestedAt, moved.updatedAt,
        moved.analysedRevision, moved.runRevision);
  }

  /**
   * Registra que o reenvio do pedido de troca saiu, e começa a esperar o sossego.
   */
  public MigrationRecord resent(Instant at) {
    return new MigrationRecord(plan, batch, run, newRun, stage, resume,
        pausedByMigration, requestedBy, reason, revision.next(), requestedAt,
        at,
        analysedRevision, runRevision);
  }

  /** A pausa que a migração pediu já foi desfeita, ou nunca houve. */
  public MigrationRecord settled(Instant at) {
    return new MigrationRecord(plan, batch, run, newRun, stage, resume, false,
        requestedBy, reason, revision.next(), requestedAt, at, analysedRevision,
        runRevision);
  }

  private MigrationRecord moveTo(MigrationStage next, Instant at) {
    return new MigrationRecord(plan, batch, run, newRun, next, resume,
        pausedByMigration, requestedBy, reason, revision.next(), requestedAt,
        at, analysedRevision, runRevision);
  }
}
