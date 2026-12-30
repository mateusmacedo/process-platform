package dev.processplatform.run.core.application.service;

import dev.processplatform.run.core.RunError;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Intervention.Kind;
import dev.processplatform.run.core.domain.model.MigrationError;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.MigrationStage;
import dev.processplatform.run.core.domain.model.MigrationTarget;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunMigrationAnalyzer;
import dev.processplatform.run.core.domain.model.RunMigrationVerdict;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.ExecutionEngine;
import dev.processplatform.run.core.domain.port.out.MigrationPlans;
import dev.processplatform.run.core.domain.port.out.MigrationReanalysis;
import dev.processplatform.run.core.domain.port.out.MigrationRecords;
import dev.processplatform.run.core.domain.port.out.MigrationTargets;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * O condutor de uma migração: avança o registro um passo por chamada, sem
 * esperar, e cada passo converge para o mesmo estado quando repetido.
 *
 * <p>
 * NOTE: cada operação sobre a execução tem a sua chave de idempotência, com o
 * nome da operação no fim; o recibo do {@code run} devolve o resultado da
 * primeira, e uma chave que serve a duas operações engoliria a segunda.
 *
 * <p>
 * WHY: o pedido {@code MIGRATE} guarda o plano que o fez, e só esse plano
 * aborta ou fecha a execução; um segundo plano não recebe o pedido.
 */
public final class MigrationConductor {

  static final String MIGRATION_REASON = "migração da execução";
  static final String RUN_CLOSED = "run_closed";
  static final String PAUSE_TIMEOUT = "pause_timeout";
  static final String PLAN_MISSING = "plan_missing";
  static final String NOT_MIGRATABLE = "not_migratable";
  static final String MIGRATION_LOST = "migration_request_lost";
  static final String MIGRATED = "migrated";
  static final String ANALYSIS_STALE = "migration_analysis_stale";
  static final String TARGET_NOT_ACTIVE = "target_not_active";
  static final String RUN_CHANGED = "run_changed_before_swap";
  static final String ANOTHER_MIGRATION = "another_migration_open";
  static final String NO_RECORD = "A migração não tem registro para esta execução.";

  /**
   * Um passo: o plano, a execução antiga e a correlação da mensagem que o pediu.
   */
  public record Step(WorkspaceId workspace, MigrationPlanId plan, RunId run,
      String correlationId) {

    public Step {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(plan, "plan");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(correlationId, "correlationId");
    }
  }

  /**
   * A resposta do board ao pedido de troca. O {@code migration} é o id do plano,
   * que com a execução antiga é a chave do registro.
   */
  public record SwapAnswer(WorkspaceId workspace, MigrationPlanId migration,
      RunId fromRun, boolean swapped, Optional<String> reason,
      String correlationId) {

    public SwapAnswer {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(migration, "migration");
      Objects.requireNonNull(fromRun, "fromRun");
      Objects.requireNonNull(reason, "reason");
      Objects.requireNonNull(correlationId, "correlationId");
    }
  }

  /**
   * As portas que o condutor consulta a partir do plano: achá-lo, resolver o
   * destino e reanalisar a execução.
   */
  public record PlanLookups(MigrationPlans plans, MigrationTargets targets,
      MigrationReanalysis reanalysis) {

    public PlanLookups {
      Objects.requireNonNull(plans, "plans");
      Objects.requireNonNull(targets, "targets");
      Objects.requireNonNull(reanalysis, "reanalysis");
    }
  }

  /**
   * O acompanhamento de uma migração: o registro de cada execução e o avanço do
   * lote que a pediu.
   */
  public record Tracking(MigrationRecords records,
      AdvanceMigrationBatch batchAdvance) {

    public Tracking {
      Objects.requireNonNull(records, "records");
      Objects.requireNonNull(batchAdvance, "batchAdvance");
    }
  }

  /**
   * Os prazos do condutor: quanto a execução pode levar para pausar e quanto o
   * pedido de troca espera a resposta do board antes de ser reenviado.
   */
  public record Timings(Duration pauseTimeout, Duration swapResendAfter) {

    public Timings {
      Objects.requireNonNull(pauseTimeout, "pauseTimeout");
      Objects.requireNonNull(swapResendAfter, "swapResendAfter");
    }
  }

  private final Runs runs;
  private final MigrationRecords records;
  private final MigrationPlans plans;
  private final MigrationTargets targets;
  private final MigrationReanalysis reanalysis;
  private final ExecutionEngine engine;
  private final AdvanceMigrationBatch batchAdvance;
  private final Clock clock;
  private final Duration pauseTimeout;
  private final Duration swapResendAfter;
  private final DeletedWorkspaces deletedWorkspaces;

  public MigrationConductor(Runs runs, Tracking tracking, PlanLookups lookups,
      ExecutionEngine engine, Clock clock, Timings timings,
      DeletedWorkspaces deletedWorkspaces) {
    this.deletedWorkspaces = Objects.requireNonNull(deletedWorkspaces,
        "deletedWorkspaces");
    this.runs = Objects.requireNonNull(runs, "runs");
    Objects.requireNonNull(tracking, "tracking");
    this.records = tracking.records();
    Objects.requireNonNull(lookups, "lookups");
    this.plans = lookups.plans();
    this.targets = lookups.targets();
    this.reanalysis = lookups.reanalysis();
    this.engine = Objects.requireNonNull(engine, "engine");
    this.batchAdvance = tracking.batchAdvance();
    this.clock = Objects.requireNonNull(clock, "clock");
    Objects.requireNonNull(timings, "timings");
    this.pauseTimeout = timings.pauseTimeout();
    this.swapResendAfter = timings.swapResendAfter();
  }

  /** Um passo do registro. */
  public Uni<MigrationRecord> advance(Step step) {
    return records.find(step.workspace(), step.plan(), step.run())
        .flatMap(found -> found.isEmpty()
            ? Uni.createFrom()
                .failure(MigrationError.transitionRefused(NO_RECORD))
            : stepOf(step, found.get()))
        .flatMap(after -> advancingBatch(step, after));
  }

  /**
   * NOTE: o avanço do lote roda também quando a mensagem chega a um registro já
   * terminal: se a entrega anterior caiu antes de enfileirar o próximo item, a
   * reentrega completa o lote.
   */
  private Uni<MigrationRecord> advancingBatch(Step step,
      MigrationRecord migrationRecord) {
    if (!migrationRecord.stage().terminal()
        || migrationRecord.batch().isEmpty()) {
      return Uni.createFrom().item(migrationRecord);
    }
    return batchAdvance.execute(step.workspace(), migrationRecord.batch().get(),
        step.correlationId()).replaceWith(migrationRecord);
  }

  /**
   * Encadeia passos na mesma entrega até a primeira espera real (a pausa ou o
   * board), o fim, ou o teto de passos; o reconciliador fica com o que travar.
   */
  public Uni<MigrationRecord> advanceUntilWait(Step step, int maxSteps) {
    return records.find(step.workspace(), step.plan(), step.run())
        .flatMap(found -> found.isEmpty()
            ? Uni.createFrom()
                .failure(MigrationError.transitionRefused(NO_RECORD))
            : chain(step, found.get(), maxSteps))
        .flatMap(after -> advancingBatch(step, after));
  }

  /**
   * Se o registro já tinha parado por causa do workspace excluído, para a
   * reentrega não ser contada como uma nova recusa.
   */
  public Uni<Boolean> abandonedByDeletion(Step step) {
    return records.find(step.workspace(), step.plan(), step.run())
        .map(found -> found
            .filter(MigrationRecord::failedByWorkspaceDeletion).isPresent());
  }

  /** Leva a resposta do board ao registro; a repetida não muda nada. */
  public Uni<MigrationRecord> answerSwap(SwapAnswer answer) {
    Step step = new Step(answer.workspace(), answer.migration(),
        answer.fromRun(),
        answer.correlationId());
    return records
        .find(answer.workspace(), answer.migration(), answer.fromRun())
        .flatMap(found -> found.isEmpty()
            ? Uni.createFrom()
                .failure(MigrationError.transitionRefused(NO_RECORD))
            : swapAnswered(step, answer, found.get()));
  }

  private Uni<MigrationRecord> chain(Step step, MigrationRecord migrationRecord,
      int remaining) {
    if (remaining <= 0 || migrationRecord.stage().terminal()) {
      return Uni.createFrom().item(migrationRecord);
    }
    return stepOf(step, migrationRecord)
        .flatMap(after -> after.stage() == migrationRecord.stage()
            ? Uni.createFrom().item(after)
            : chain(step, after, remaining - 1));
  }

  private Uni<MigrationRecord> stepOf(Step step,
      MigrationRecord migrationRecord) {
    return switch (migrationRecord.stage()) {
      case REQUESTED -> requested(step, migrationRecord);
      case PAUSING -> pausing(step, migrationRecord);
      case PREPARED -> swapRequested(step, migrationRecord);
      case SWAP_REQUESTED -> resendSwap(step, migrationRecord);
      case SWAPPED -> closeOld(step, migrationRecord);
      case OLD_CLOSED -> openNew(step, migrationRecord);
      case STARTED -> startNew(step, migrationRecord);
      case ABORTED -> migrationRecord.pausedByMigration()
          ? settle(step, migrationRecord)
          : Uni.createFrom().item(migrationRecord);
      case DONE, FAILED -> Uni.createFrom().item(migrationRecord);
    };
  }

  private Uni<MigrationRecord> requested(Step step,
      MigrationRecord migrationRecord) {
    return loadRun(step).flatMap(run -> {
      if (run.isClosed()) {
        return abort(step, migrationRecord, RUN_CLOSED);
      }
      if (analysisStale(migrationRecord, run)) {
        return abort(step, migrationRecord, ANALYSIS_STALE);
      }
      if (foreignMigration(step, run)) {
        return abortForeign(step, migrationRecord, ANOTHER_MIGRATION);
      }
      return save(step, migrationRecord.pausing(!run.isPaused(), now()));
    });
  }

  private Uni<MigrationRecord> pausing(Step step,
      MigrationRecord migrationRecord) {
    return loadRun(step).flatMap(run -> {
      if (run.isClosed()) {
        return abort(step, migrationRecord, RUN_CLOSED);
      }
      if (foreignMigration(step, run)) {
        return abortForeign(step, migrationRecord, ANOTHER_MIGRATION);
      }
      if (!run.isPaused()) {
        if (expired(migrationRecord)) {
          return abort(step, migrationRecord, PAUSE_TIMEOUT);
        }
        if (!run.awaits(Kind.PAUSE)) {
          return mutate(step, "PAUSE",
              current -> current.requestPause(Optional.of(MIGRATION_REASON),
                  authorship(step, migrationRecord, "PAUSE")))
              .replaceWith(migrationRecord);
        }
        return Uni.createFrom().item(migrationRecord);
      }
      return analyze(step, migrationRecord, run);
    });
  }

  private Uni<MigrationRecord> analyze(Step step,
      MigrationRecord migrationRecord,
      ProcessRun run) {
    return withPlan(step, migrationRecord, plan -> reanalysis
        .reanalyze(step.workspace(), plan,
            run.withoutMigrationOf(ownerOf(step)),
            RunMigrationAnalyzer.Phase.AFTER_PAUSE, step.correlationId())
        .flatMap(verdict -> switch (verdict) {
          case RunMigrationVerdict.Migratable migratable ->
            requestMigration(step, migrationRecord, migratable);
          case RunMigrationVerdict.NotMigratable refused ->
            abort(step, migrationRecord, NOT_MIGRATABLE);
        }));
  }

  private Uni<MigrationRecord> requestMigration(Step step,
      MigrationRecord migrationRecord,
      RunMigrationVerdict.Migratable migratable) {
    return mutate(step, "MIGRATE",
        run -> run.requestMigration(
            authorship(step, migrationRecord, "MIGRATE"),
            ownerOf(step)))
        .flatMap(saved -> save(step,
            migrationRecord.prepare(migratable.entry(), now(),
                Optional.of(saved.revision()))));
  }

  private Uni<MigrationRecord> swapRequested(Step step,
      MigrationRecord migrationRecord) {
    return loadRun(step).flatMap(run -> {
      if (!run.awaits(Kind.MIGRATE) || !ownerOf(step)
          .equals(run.migrationOwner().orElse(null))) {
        return abort(step, migrationRecord, MIGRATION_LOST);
      }
      if (migrationRecord.runRevision()
          .filter(revision -> !revision.equals(run.revision()))
          .isPresent()) {
        return abort(step, migrationRecord, RUN_CHANGED);
      }
      return withPlan(step, migrationRecord, plan -> targets
          .resolve(step.workspace(), plan, step.correlationId())
          .flatMap(target -> target.version().filter(PublishedVersion::active)
              .isPresent()
                  ? sendSwap(step, migrationRecord, plan, target)
                  : abort(step, migrationRecord, TARGET_NOT_ACTIVE)));
    });
  }

  /**
   * Grava {@code SWAP_REQUESTED} antes do fato: uma queda entre as duas
   * gravações deixa o registro esperando, e o reenvio manda o fato.
   */
  private Uni<MigrationRecord> sendSwap(Step step,
      MigrationRecord migrationRecord,
      MigrationPlan plan, MigrationTarget target) {
    return save(step,
        migrationRecord.advance(MigrationStage.SWAP_REQUESTED, now()))
        .flatMap(saved -> mutate(step, "SWAP",
            run -> Change.of(run, swapFact(authorship(step, saved, "SWAP"),
                saved, plan, target, run)))
            .replaceWith(saved));
  }

  private RunFact swapFact(Authorship by, MigrationRecord migrationRecord,
      MigrationPlan plan, MigrationTarget target, ProcessRun run) {
    return new RunFact.MigrationSwapRequested(by.occurrence(run.id().value()),
        plan.id().value(), run.card().value(), run.board().value(),
        run.id().value(), migrationRecord.newRun().value(),
        target.to().processId(),
        target.to().version(), target.milestones());
  }

  private Uni<MigrationRecord> swapAnswered(Step step, SwapAnswer answer,
      MigrationRecord migrationRecord) {
    boolean waiting = migrationRecord.stage() == MigrationStage.SWAP_REQUESTED
        || migrationRecord.stage() == MigrationStage.PREPARED;
    if (!waiting) {
      return Uni.createFrom().item(migrationRecord);
    }
    if (!answer.swapped()) {
      return abort(step, migrationRecord,
          "board_refused:" + answer.reason().orElse(""));
    }
    if (migrationRecord.stage() == MigrationStage.SWAP_REQUESTED) {
      return save(step, migrationRecord.advance(MigrationStage.SWAPPED, now()));
    }
    return save(step,
        migrationRecord.advance(MigrationStage.SWAP_REQUESTED, now()))
        .flatMap(requested -> save(step,
            requested.advance(MigrationStage.SWAPPED, now())));
  }

  /**
   * Reenvia o pedido de troca quando ele passou do sossego sem resposta. Não
   * aborta: o board pode já ter trocado, e a resposta pode estar atrasada.
   */
  private Uni<MigrationRecord> resendSwap(Step step,
      MigrationRecord migrationRecord) {
    if (!quietSince(migrationRecord, swapResendAfter)) {
      return Uni.createFrom().item(migrationRecord);
    }
    return plans.find(step.workspace(), step.plan()).flatMap(found -> {
      if (found.isEmpty()) {
        return Uni.createFrom().failure(MigrationError.planInvalid(
            "O plano da migração não foi encontrado para reenviar a troca."));
      }
      return targets
          .resolve(step.workspace(), found.get(), step.correlationId())
          .flatMap(
              target -> resend(step, migrationRecord, found.get(), target));
    });
  }

  private Uni<MigrationRecord> resend(Step step,
      MigrationRecord migrationRecord,
      MigrationPlan plan, MigrationTarget target) {
    Instant sentAt = now();
    String operation = "RESEND:" + migrationRecord.revision().value();
    Authorship by = new Authorship(step.workspace(), Actor.system(),
        causeOf(step, operation), sentAt);
    return loadRun(step).flatMap(run -> RunWrites.save(runs, step.workspace(),
        Change.of(run, swapFact(by, migrationRecord, plan, target, run)),
        context(step, operation)))
        .flatMap(ignored -> save(step, migrationRecord.resent(sentAt)));
  }

  /**
   * Conclui a migração abortada cuja pausa ainda não foi desfeita: pede a
   * retomada se a execução pausou, e espera se a pausa ainda não chegou.
   */
  private Uni<MigrationRecord> settle(Step step,
      MigrationRecord migrationRecord) {
    return loadRun(step).flatMap(run -> {
      if (run.isClosed() || !run.isPaused() && !run.awaits(Kind.PAUSE)) {
        return save(step, migrationRecord.settled(now()));
      }
      if (!run.isPaused() || run.awaits(Kind.RESUME)) {
        return Uni.createFrom().item(migrationRecord);
      }
      return mutate(step, "SETTLE",
          current -> current.requestResumption(
              Optional.of(MIGRATION_REASON),
              authorship(step, migrationRecord, "SETTLE")))
          .flatMap(ignored -> save(step, migrationRecord.settled(now())));
    });
  }

  private Uni<MigrationRecord> closeOld(Step step,
      MigrationRecord migrationRecord) {
    return withPlan(step, migrationRecord,
        plan -> mutate(step, "CLOSE", run -> run.isClosed()
            ? Change.none(run)
            : run.closeMigrated(migrationRecord.newRun(), plan.to().version(),
                activationOf(migrationRecord), migrationRecord.requestedBy(),
                plan.id().value(),
                authorship(step, migrationRecord, "CLOSE"), ownerOf(step)))
            .flatMap(ignored -> save(step,
                migrationRecord.advance(MigrationStage.OLD_CLOSED, now()))));
  }

  private Uni<MigrationRecord> openNew(Step step,
      MigrationRecord migrationRecord) {
    return withPlan(step, migrationRecord, plan -> targets
        .resolve(step.workspace(), plan, step.correlationId())
        .flatMap(target -> loadRun(step)
            .flatMap(old -> engine
                .terminate(old, MIGRATED, context(step, "TERMINATE"))
                .flatMap(ignored -> opened(step, migrationRecord, old,
                    target)))));
  }

  private Uni<MigrationRecord> opened(Step step,
      MigrationRecord migrationRecord, ProcessRun old,
      MigrationTarget target) {
    return createNew(step, migrationRecord, old, target)
        .map(created -> migrationRecord.advance(MigrationStage.STARTED, now()))
        .onFailure(MigrationConductor::isDeletedWorkspace)
        .recoverWithItem(
            () -> migrationRecord.abandonedByWorkspaceDeletion(now()))
        .flatMap(after -> save(step, after));
  }

  private static boolean isDeletedWorkspace(Throwable failure) {
    return failure instanceof RunError error
        && error.code() == RunError.Code.WORKSPACE_DELETED;
  }

  private Uni<ProcessRun> createNew(Step step, MigrationRecord migrationRecord,
      ProcessRun old, MigrationTarget target) {
    return runs.find(step.workspace(), migrationRecord.newRun())
        .map(Optional::ofNullable)
        .flatMap(existing -> existing.isPresent()
            ? Uni.createFrom().item(existing.get())
            : deletedWorkspaces.refuseDeleted(step.workspace())
                .chain(() -> runs.create(step.workspace(),
                    ProcessRun.startMigrated(migrationRecord.newRun(), old,
                        target.to(), target.version(), target.milestones(),
                        authorship(step, migrationRecord, "CREATE")),
                    context(step, "CREATE"))));
  }

  /**
   * Inicia a execução nova. Se ela já nasceu fechada (a versão de destino
   * ficou inativa), não a inicia: o banco já a fechou como falha.
   */
  private Uni<MigrationRecord> startNew(Step step,
      MigrationRecord migrationRecord) {
    return RunLookup.require(runs, step.workspace(), migrationRecord.newRun())
        .flatMap(created -> created.isClosed()
            ? Uni.createFrom().voidItem()
            : engine.start(created, context(step, "START"),
                migrationRecord.resume()))
        .flatMap(
            ignored -> save(step,
                migrationRecord.advance(MigrationStage.DONE, now())));
  }

  /**
   * Desfaz o pedido de migração, se é deste plano, e pede a retomada se a
   * migração pausou a execução. Só vale antes do ponto sem volta.
   */
  private Uni<MigrationRecord> abort(Step step, MigrationRecord migrationRecord,
      String reason) {
    return mutate(step, "ABORT_MIGRATE",
        run -> run.abortMigration(
            authorship(step, migrationRecord, "ABORT_MIGRATE"),
            ownerOf(step)))
        .flatMap(ignored -> mutate(step, "ABORT_RESUME",
            run -> migrationRecord.pausedByMigration() && run.isPaused()
                ? run.requestResumption(Optional.of(reason),
                    authorship(step, migrationRecord, "ABORT_RESUME"))
                : Change.none(run)))
        .flatMap(
            ignored -> save(step,
                migrationRecord.end(MigrationStage.ABORTED, reason,
                    now())));
  }

  /** Recusa um registro que a execução não pode aceitar, sem tocar nela. */
  private Uni<MigrationRecord> abortForeign(Step step,
      MigrationRecord migrationRecord,
      String reason) {
    return save(step, migrationRecord.abortedWithoutPause(reason, now()));
  }

  private Uni<MigrationRecord> withPlan(Step step,
      MigrationRecord migrationRecord,
      Function<MigrationPlan, Uni<MigrationRecord>> next) {
    return plans.find(step.workspace(), step.plan()).flatMap(found -> {
      if (found.isPresent()) {
        return next.apply(found.get());
      }
      if (migrationRecord.stage().beforeSwap()) {
        return abort(step, migrationRecord, PLAN_MISSING);
      }
      return Uni.createFrom().failure(MigrationError.planInvalid(
          "O plano da migração já trocou a reserva e não foi encontrado."));
    });
  }

  /** Uma operação sobre a execução, com a chave da operação. */
  private Uni<ProcessRun> mutate(Step step, String operation,
      Function<ProcessRun, Change<ProcessRun>> change) {
    return RunWrites.retrying(() -> loadRun(step).flatMap(run -> RunWrites.save(
        runs, step.workspace(), change.apply(run), context(step, operation))));
  }

  private Uni<ProcessRun> loadRun(Step step) {
    return RunLookup.require(runs, step.workspace(), step.run());
  }

  private Uni<MigrationRecord> save(Step step,
      MigrationRecord migrationRecord) {
    return records.save(step.workspace(), migrationRecord);
  }

  private boolean foreignMigration(Step step, ProcessRun run) {
    return run.migrationOwner()
        .filter(owner -> !owner.equals(ownerOf(step)))
        .isPresent();
  }

  private static boolean analysisStale(MigrationRecord migrationRecord,
      ProcessRun run) {
    return migrationRecord.analysedRevision()
        .filter(analysed -> !analysed.equals(run.revision()))
        .isPresent();
  }

  private static String ownerOf(Step step) {
    return step.plan().value();
  }

  private Authorship authorship(Step step, MigrationRecord migrationRecord,
      String operation) {
    return new Authorship(step.workspace(), Actor.system(),
        causeOf(step, operation), migrationRecord.updatedAt());
  }

  private CommandContext context(Step step, String operation) {
    IdempotencyKey cause = causeOf(step, operation);
    return new CommandContext(Actor.system(), cause, cause.value(),
        step.correlationId());
  }

  private IdempotencyKey causeOf(Step step, String operation) {
    return new IdempotencyKey("migration:" + step.plan().value() + ":"
        + step.run().value() + ":" + operation);
  }

  private ActivationId activationOf(MigrationRecord migrationRecord) {
    return new ActivationId(migrationRecord.resume()
        .orElseThrow(() -> MigrationError.transitionRefused(
            "A migração chegou à troca sem a entrada de retomada."))
        .activationId());
  }

  private boolean expired(MigrationRecord migrationRecord) {
    return now().isAfter(migrationRecord.updatedAt().plus(pauseTimeout));
  }

  private boolean quietSince(MigrationRecord migrationRecord, Duration quiet) {
    return !now().isBefore(migrationRecord.updatedAt().plus(quiet));
  }

  private Instant now() {
    return clock.instant();
  }
}
