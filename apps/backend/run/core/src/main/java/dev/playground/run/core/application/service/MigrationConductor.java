package dev.playground.run.core.application.service;

import dev.playground.run.core.domain.model.ActivationId;
import dev.playground.run.core.domain.model.Actor;
import dev.playground.run.core.domain.model.Authorship;
import dev.playground.run.core.domain.model.Change;
import dev.playground.run.core.domain.model.CommandContext;
import dev.playground.run.core.domain.model.IdempotencyKey;
import dev.playground.run.core.domain.model.Intervention.Kind;
import dev.playground.run.core.domain.model.MigrationError;
import dev.playground.run.core.domain.model.MigrationPlan;
import dev.playground.run.core.domain.model.MigrationPlanId;
import dev.playground.run.core.domain.model.MigrationRecord;
import dev.playground.run.core.domain.model.MigrationStage;
import dev.playground.run.core.domain.model.MigrationTarget;
import dev.playground.run.core.domain.model.ProcessRun;
import dev.playground.run.core.domain.model.PublishedVersion;
import dev.playground.run.core.domain.model.RunFact;
import dev.playground.run.core.domain.model.RunId;
import dev.playground.run.core.domain.model.RunMigrationVerdict;
import dev.playground.run.core.domain.model.WorkspaceId;
import dev.playground.run.core.domain.port.out.ExecutionEngine;
import dev.playground.run.core.domain.port.out.MigrationPlans;
import dev.playground.run.core.domain.port.out.MigrationRecords;
import dev.playground.run.core.domain.model.RunMigrationAnalyzer;
import dev.playground.run.core.domain.port.out.MigrationReanalysis;
import dev.playground.run.core.domain.port.out.MigrationTargets;
import dev.playground.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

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

  /** Um passo: o plano, a execução antiga e a correlação da mensagem que o pediu. */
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

  public MigrationConductor(Runs runs, MigrationRecords records,
      MigrationPlans plans, MigrationTargets targets,
      MigrationReanalysis reanalysis, ExecutionEngine engine,
      AdvanceMigrationBatch batchAdvance, Clock clock,
      Duration pauseTimeout, Duration swapResendAfter) {
    this.runs = Objects.requireNonNull(runs, "runs");
    this.records = Objects.requireNonNull(records, "records");
    this.plans = Objects.requireNonNull(plans, "plans");
    this.targets = Objects.requireNonNull(targets, "targets");
    this.reanalysis = Objects.requireNonNull(reanalysis, "reanalysis");
    this.engine = Objects.requireNonNull(engine, "engine");
    this.batchAdvance = Objects.requireNonNull(batchAdvance, "batchAdvance");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.pauseTimeout = Objects.requireNonNull(pauseTimeout, "pauseTimeout");
    this.swapResendAfter = Objects.requireNonNull(swapResendAfter,
        "swapResendAfter");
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
      MigrationRecord record) {
    if (!record.stage().terminal() || record.batch().isEmpty()) {
      return Uni.createFrom().item(record);
    }
    return batchAdvance.execute(step.workspace(), record.batch().get(),
        step.correlationId()).replaceWith(record);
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

  private Uni<MigrationRecord> chain(Step step, MigrationRecord record,
      int remaining) {
    if (remaining <= 0 || record.stage().terminal()) {
      return Uni.createFrom().item(record);
    }
    return stepOf(step, record).flatMap(after -> after.stage() == record.stage()
        ? Uni.createFrom().item(after)
        : chain(step, after, remaining - 1));
  }

  private Uni<MigrationRecord> stepOf(Step step, MigrationRecord record) {
    return switch (record.stage()) {
      case REQUESTED -> requested(step, record);
      case PAUSING -> pausing(step, record);
      case PREPARED -> swapRequested(step, record);
      case SWAP_REQUESTED -> resendSwap(step, record);
      case SWAPPED -> closeOld(step, record);
      case OLD_CLOSED -> openNew(step, record);
      case STARTED -> startNew(step, record);
      case ABORTED -> record.pausedByMigration()
          ? settle(step, record)
          : Uni.createFrom().item(record);
      case DONE, FAILED -> Uni.createFrom().item(record);
    };
  }

  private Uni<MigrationRecord> requested(Step step, MigrationRecord record) {
    return loadRun(step).flatMap(run -> {
      if (run.isClosed()) {
        return abort(step, record, RUN_CLOSED);
      }
      if (analysisStale(record, run)) {
        return abort(step, record, ANALYSIS_STALE);
      }
      if (foreignMigration(step, run)) {
        return abortForeign(step, record, ANOTHER_MIGRATION);
      }
      return save(step, record.pausing(!run.isPaused(), now()));
    });
  }

  private Uni<MigrationRecord> pausing(Step step, MigrationRecord record) {
    return loadRun(step).flatMap(run -> {
      if (run.isClosed()) {
        return abort(step, record, RUN_CLOSED);
      }
      if (foreignMigration(step, run)) {
        return abortForeign(step, record, ANOTHER_MIGRATION);
      }
      if (!run.isPaused()) {
        if (expired(record)) {
          return abort(step, record, PAUSE_TIMEOUT);
        }
        if (!run.awaits(Kind.PAUSE)) {
          return mutate(step, record, "PAUSE",
              current -> current.requestPause(Optional.of(MIGRATION_REASON),
                  authorship(step, record, "PAUSE")))
              .replaceWith(record);
        }
        return Uni.createFrom().item(record);
      }
      return analyze(step, record, run);
    });
  }

  private Uni<MigrationRecord> analyze(Step step, MigrationRecord record,
      ProcessRun run) {
    return withPlan(step, record, plan -> reanalysis
        .reanalyze(step.workspace(), plan,
            run.withoutMigrationOf(ownerOf(step)),
            RunMigrationAnalyzer.Phase.AFTER_PAUSE)
        .flatMap(verdict -> switch (verdict) {
          case RunMigrationVerdict.Migratable migratable ->
            requestMigration(step, record, migratable);
          case RunMigrationVerdict.NotMigratable refused ->
            abort(step, record, NOT_MIGRATABLE);
        }));
  }

  private Uni<MigrationRecord> requestMigration(Step step,
      MigrationRecord record,
      RunMigrationVerdict.Migratable migratable) {
    return mutate(step, record, "MIGRATE",
        run -> run.requestMigration(authorship(step, record, "MIGRATE"),
            ownerOf(step)))
        .flatMap(saved -> save(step, record.prepare(migratable.entry(), now(),
            Optional.of(saved.revision()))));
  }

  private Uni<MigrationRecord> swapRequested(Step step,
      MigrationRecord record) {
    return loadRun(step).flatMap(run -> {
      if (!run.awaits(Kind.MIGRATE) || !ownerOf(step)
          .equals(run.migrationOwner().orElse(null))) {
        return abort(step, record, MIGRATION_LOST);
      }
      if (record.runRevision()
          .filter(revision -> !revision.equals(run.revision()))
          .isPresent()) {
        return abort(step, record, RUN_CHANGED);
      }
      return withPlan(step, record, plan -> targets
          .resolve(step.workspace(), plan)
          .flatMap(target -> target.version().filter(PublishedVersion::active)
              .isPresent()
                  ? sendSwap(step, record, plan, target)
                  : abort(step, record, TARGET_NOT_ACTIVE)));
    });
  }

  /**
   * Grava {@code SWAP_REQUESTED} antes do fato: uma queda entre as duas
   * gravações deixa o registro esperando, e o reenvio manda o fato.
   */
  private Uni<MigrationRecord> sendSwap(Step step, MigrationRecord record,
      MigrationPlan plan, MigrationTarget target) {
    return save(step, record.advance(MigrationStage.SWAP_REQUESTED, now()))
        .flatMap(saved -> mutate(step, saved, "SWAP",
            run -> Change.of(run, swapFact(authorship(step, saved, "SWAP"),
                saved, plan, target, run)))
            .replaceWith(saved));
  }

  private RunFact swapFact(Authorship by, MigrationRecord record,
      MigrationPlan plan, MigrationTarget target, ProcessRun run) {
    return new RunFact.MigrationSwapRequested(by.occurrence(run.id().value()),
        plan.id().value(), run.card().value(), run.board().value(),
        run.id().value(), record.newRun().value(), target.to().processId(),
        target.to().version(), target.milestones());
  }

  private Uni<MigrationRecord> swapAnswered(Step step, SwapAnswer answer,
      MigrationRecord record) {
    boolean waiting = record.stage() == MigrationStage.SWAP_REQUESTED
        || record.stage() == MigrationStage.PREPARED;
    if (!waiting) {
      return Uni.createFrom().item(record);
    }
    if (!answer.swapped()) {
      return abort(step, record, "board_refused:" + answer.reason().orElse(""));
    }
    if (record.stage() == MigrationStage.SWAP_REQUESTED) {
      return save(step, record.advance(MigrationStage.SWAPPED, now()));
    }
    return save(step, record.advance(MigrationStage.SWAP_REQUESTED, now()))
        .flatMap(requested -> save(step,
            requested.advance(MigrationStage.SWAPPED, now())));
  }

  /**
   * Reenvia o pedido de troca quando ele passou do sossego sem resposta. Não
   * aborta: o board pode já ter trocado, e a resposta pode estar atrasada.
   */
  private Uni<MigrationRecord> resendSwap(Step step, MigrationRecord record) {
    if (!quietSince(record, swapResendAfter)) {
      return Uni.createFrom().item(record);
    }
    return plans.find(step.workspace(), step.plan()).flatMap(found -> {
      if (found.isEmpty()) {
        return Uni.createFrom().failure(MigrationError.planInvalid(
            "O plano da migração não foi encontrado para reenviar a troca."));
      }
      return targets.resolve(step.workspace(), found.get())
          .flatMap(target -> resend(step, record, found.get(), target));
    });
  }

  private Uni<MigrationRecord> resend(Step step, MigrationRecord record,
      MigrationPlan plan, MigrationTarget target) {
    Instant sentAt = now();
    String operation = "RESEND:" + record.revision().value();
    Authorship by = new Authorship(step.workspace(), Actor.system(),
        causeOf(step, operation), sentAt);
    return loadRun(step).flatMap(run -> RunWrites.save(runs, step.workspace(),
        Change.of(run, swapFact(by, record, plan, target, run)),
        context(step, operation)))
        .flatMap(ignored -> save(step, record.resent(sentAt)));
  }

  /**
   * Conclui a migração abortada cuja pausa ainda não foi desfeita: pede a
   * retomada se a execução pausou, e espera se a pausa ainda não chegou.
   */
  private Uni<MigrationRecord> settle(Step step, MigrationRecord record) {
    return loadRun(step).flatMap(run -> {
      if (run.isClosed() || !run.isPaused() && !run.awaits(Kind.PAUSE)) {
        return save(step, record.settled(now()));
      }
      if (!run.isPaused() || run.awaits(Kind.RESUME)) {
        return Uni.createFrom().item(record);
      }
      return mutate(step, record, "SETTLE",
          current -> current.requestResumption(
              Optional.of(MIGRATION_REASON),
              authorship(step, record, "SETTLE")))
          .flatMap(ignored -> save(step, record.settled(now())));
    });
  }

  private Uni<MigrationRecord> closeOld(Step step, MigrationRecord record) {
    return withPlan(step, record,
        plan -> mutate(step, record, "CLOSE", run -> run.isClosed()
            ? Change.none(run)
            : run.closeMigrated(record.newRun(), plan.to().version(),
                activationOf(record), record.requestedBy(), plan.id().value(),
                authorship(step, record, "CLOSE"), ownerOf(step)))
            .flatMap(ignored -> save(step,
                record.advance(MigrationStage.OLD_CLOSED, now()))));
  }

  private Uni<MigrationRecord> openNew(Step step, MigrationRecord record) {
    return withPlan(step, record, plan -> targets
        .resolve(step.workspace(), plan)
        .flatMap(target -> loadRun(step)
            .flatMap(old -> engine.terminate(old, MIGRATED)
                .flatMap(ignored -> createNew(step, record, old, target)))
            .flatMap(ignored -> save(step,
                record.advance(MigrationStage.STARTED, now())))));
  }

  private Uni<ProcessRun> createNew(Step step, MigrationRecord record,
      ProcessRun old, MigrationTarget target) {
    return runs.find(step.workspace(), record.newRun())
        .map(Optional::ofNullable)
        .flatMap(existing -> existing.isPresent()
            ? Uni.createFrom().item(existing.get())
            : runs.create(step.workspace(), ProcessRun.startMigrated(
                record.newRun(), old, target.to(), target.version(),
                target.milestones(), authorship(step, record, "CREATE")),
                context(step, "CREATE")));
  }

  /**
   * Inicia a execução nova. Se ela já nasceu fechada (a versão de destino
   * ficou inativa), não a inicia: o banco já a fechou como falha.
   */
  private Uni<MigrationRecord> startNew(Step step, MigrationRecord record) {
    return RunLookup.require(runs, step.workspace(), record.newRun())
        .flatMap(created -> created.isClosed()
            ? Uni.createFrom().voidItem()
            : engine.start(created, context(step, "START"), record.resume()))
        .flatMap(
            ignored -> save(step, record.advance(MigrationStage.DONE, now())));
  }

  /**
   * Desfaz o pedido de migração, se é deste plano, e pede a retomada se a
   * migração pausou a execução. Só vale antes do ponto sem volta.
   */
  private Uni<MigrationRecord> abort(Step step, MigrationRecord record,
      String reason) {
    return mutate(step, record, "ABORT_MIGRATE",
        run -> run.abortMigration(authorship(step, record, "ABORT_MIGRATE"),
            ownerOf(step)))
        .flatMap(ignored -> mutate(step, record, "ABORT_RESUME",
            run -> record.pausedByMigration() && run.isPaused()
                ? run.requestResumption(Optional.of(reason),
                    authorship(step, record, "ABORT_RESUME"))
                : Change.none(run)))
        .flatMap(
            ignored -> save(step, record.end(MigrationStage.ABORTED, reason,
                now())));
  }

  /** Recusa um registro que a execução não pode aceitar, sem tocar nela. */
  private Uni<MigrationRecord> abortForeign(Step step, MigrationRecord record,
      String reason) {
    return save(step, record.abortedWithoutPause(reason, now()));
  }

  private Uni<MigrationRecord> withPlan(Step step, MigrationRecord record,
      Function<MigrationPlan, Uni<MigrationRecord>> next) {
    return plans.find(step.workspace(), step.plan()).flatMap(found -> {
      if (found.isPresent()) {
        return next.apply(found.get());
      }
      if (record.stage().beforeSwap()) {
        return abort(step, record, PLAN_MISSING);
      }
      return Uni.createFrom().failure(MigrationError.planInvalid(
          "O plano da migração já trocou a reserva e não foi encontrado."));
    });
  }

  /** Uma operação sobre a execução, com a chave da operação. */
  private Uni<ProcessRun> mutate(Step step, MigrationRecord record,
      String operation, Function<ProcessRun, Change<ProcessRun>> change) {
    return RunWrites.retrying(() -> loadRun(step).flatMap(run -> RunWrites.save(
        runs, step.workspace(), change.apply(run), context(step, operation))));
  }

  private Uni<ProcessRun> loadRun(Step step) {
    return RunLookup.require(runs, step.workspace(), step.run());
  }

  private Uni<MigrationRecord> save(Step step, MigrationRecord record) {
    return records.save(step.workspace(), record);
  }

  private boolean foreignMigration(Step step, ProcessRun run) {
    return run.migrationOwner()
        .filter(owner -> !owner.equals(ownerOf(step)))
        .isPresent();
  }

  private static boolean analysisStale(MigrationRecord record, ProcessRun run) {
    return record.analysedRevision()
        .filter(analysed -> !analysed.equals(run.revision()))
        .isPresent();
  }

  private static String ownerOf(Step step) {
    return step.plan().value();
  }

  private Authorship authorship(Step step, MigrationRecord record,
      String operation) {
    return new Authorship(step.workspace(), Actor.system(),
        causeOf(step, operation), record.updatedAt());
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

  private ActivationId activationOf(MigrationRecord record) {
    return new ActivationId(record.resume()
        .orElseThrow(() -> MigrationError.transitionRefused(
            "A migração chegou à troca sem a entrada de retomada."))
        .activationId());
  }

  private boolean expired(MigrationRecord record) {
    return now().isAfter(record.updatedAt().plus(pauseTimeout));
  }

  private boolean quietSince(MigrationRecord record, Duration quiet) {
    return !now().isBefore(record.updatedAt().plus(quiet));
  }

  private Instant now() {
    return clock.instant();
  }
}
