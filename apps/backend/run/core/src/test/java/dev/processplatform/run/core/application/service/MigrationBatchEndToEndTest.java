package dev.processplatform.run.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.run.core.RunSamples;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.CommandRequest;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Intervention.Kind;
import dev.processplatform.run.core.domain.model.MigrationAnalysis;
import dev.processplatform.run.core.domain.model.MigrationAnalysisId;
import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationBatchId;
import dev.processplatform.run.core.domain.model.MigrationBlock;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.MigrationStage;
import dev.processplatform.run.core.domain.model.MigrationTarget;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunMigrationAnalyzer;
import dev.processplatform.run.core.domain.model.RunMigrationVerdict;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MigrationReanalysis;
import dev.processplatform.run.core.domain.port.out.MigrationTargets;
import io.smallrye.mutiny.Uni;

/**
 * O lote de ponta a ponta com dublês: a análise prévia, o início do lote, o
 * condutor e o avanço dos itens. Uma execução falha depois da pausa, porque a
 * reanálise com a execução pausada já não a aceita.
 */
class MigrationBatchEndToEndTest {

  private static final WorkspaceId WORKSPACE = RunSamples.WORKSPACE;
  private static final MigrationPlanId PLAN = new MigrationPlanId("plan-1");
  private static final CommandRequest ANALYSIS_COMMAND = new CommandRequest(
      new IdempotencyKey("k-analysis"), "hash-analysis", "corr-1");
  private static final CommandRequest BATCH_COMMAND = new CommandRequest(
      new IdempotencyKey("k-batch"), "hash-batch", "corr-1");
  private static final Duration PAUSE_TIMEOUT = Duration.ofMinutes(5);
  private static final Duration SWAP_RESEND_AFTER = Duration.ofSeconds(30);
  private static final int RUN_COUNT = 20;
  private static final int MAX_IN_FLIGHT = 5;
  private static final RunId FAILING = new RunId("run-07");

  private final List<RunId> runIds = new ArrayList<>();
  private Clock clock;
  private FakeGrants grants;
  private InMemoryRuns runs;
  private InMemoryMigrationPlans plans;
  private InMemoryMigrationAnalyses analyses;
  private InMemoryMigrationBatches batches;
  private InMemoryMigrationRecords records;
  private InMemoryMigrationRequests requests;
  private FakeExecutionEngine engine;
  private MigrationConductor conductor;
  private AdvanceMigrationBatch advance;
  private int contexts;
  private int maxSeenInFlight;

  private static MigrationKey newKey() {
    return new MigrationKey(new dev.processplatform.idempotency.IdempotencyKey(
        UUID.randomUUID().toString()), "hash", () -> {
        });
  }

  @BeforeEach
  void setUp() {
    clock = Clock.fixed(RunSamples.NOW, ZoneOffset.UTC);
    grants = new FakeGrants().allow(WORKSPACE, RunPermission.MIGRATE);
    runs = new InMemoryRuns();
    plans = new InMemoryMigrationPlans();
    analyses = new InMemoryMigrationAnalyses();
    batches = new InMemoryMigrationBatches();
    records = new InMemoryMigrationRecords();
    requests = new InMemoryMigrationRequests(analyses, batches, records);
    engine = new FakeExecutionEngine();
    advance = new AdvanceMigrationBatch(batches, records, analyses, requests,
        clock);
    conductor = new MigrationConductor(runs,
        new MigrationConductor.Tracking(records, advance),
        new MigrationConductor.PlanLookups(plans, targets(), reanalysis()),
        engine, clock,
        new MigrationConductor.Timings(PAUSE_TIMEOUT, SWAP_RESEND_AFTER),
        NoWorkspaceDeleted.check());
    for (int index = 1; index <= RUN_COUNT; index++) {
      RunId run = new RunId(String.format("run-%02d", index));
      runIds.add(run);
      runs.put(WORKSPACE, activeRun(run));
    }
    plans.save(WORKSPACE, new MigrationPlan(PLAN, WORKSPACE, RunSamples.PROCESS,
        new ProcessRef("p-buy", 3),
        Map.of(), Revision.unsaved(), Actor.system(), RunSamples.NOW))
        .await().indefinitely();
  }

  @Test
  void nineteenRunsMigrateAndTheFailingOneIsReportedWithItsReason() {
    MigrationBatch batch = startBatch(analysedAll());

    drive();

    MigrationBatch.Report report = report(batch.id());
    assertEquals(RUN_COUNT - 1, report.done());
    assertEquals(1, report.failed());
    assertEquals(List.of(new MigrationBatch.Failure(FAILING,
        MigrationConductor.NOT_MIGRATABLE)), report.failures());
    assertEquals(RUN_COUNT - 1, count("run.migrated.v1"));
    assertEquals(0, count("run.closed.v1"));
    assertEquals(RUN_COUNT - 1, starts());
    assertTrue(maxSeenInFlight <= MAX_IN_FLIGHT);
  }

  @Test
  void cancellingBeforeTheItemsStartLeavesThemUntouched() {
    MigrationBatch batch = startBatch(analysedAll());
    new CancelMigrationBatch(grants, batches, records,
        batches.receipts(), clock)
        .execute(WORKSPACE, batch.id(), newKey()).await().indefinitely();
    for (RunId run : requests.sent()) {
      conductor.advanceUntilWait(step(run), 16).await().indefinitely();
    }

    drive();

    MigrationBatch.Report report = report(batch.id());
    assertEquals(0, report.done());
    assertEquals(RUN_COUNT, report.cancelled());
    assertEquals(0, count("run.migrated.v1"));
    assertEquals(0, starts());
    assertEquals(MAX_IN_FLIGHT, stagesOf(MigrationStage.ABORTED));
    assertEquals(0, inFlight());
  }

  private MigrationBatch startBatch(MigrationAnalysisId analysis) {
    return new StartMigrationBatch(grants, plans, analyses, batches, records,
        requests, clock).execute(WORKSPACE, PLAN,
            new StartMigrationBatch.Request(analysis, runIds, Optional.empty(),
                Optional.of(MAX_IN_FLIGHT)),
            BATCH_COMMAND)
        .await().indefinitely();
  }

  private MigrationAnalysisId analysedAll() {
    MigrationAnalysis started = new RequestMigrationAnalysis(grants, plans,
        analyses, requests, clock).execute(WORKSPACE, PLAN, ANALYSIS_COMMAND)
        .await().indefinitely();
    new AnalyzeMigrationPlan(analyses, plans, runs, reanalysis(), clock)
        .execute(WORKSPACE, started.id(), ANALYSIS_COMMAND.correlationId())
        .await().indefinitely();
    return started.id();
  }

  /** Entrega as mensagens dos itens até nenhum estar em curso. */
  private void drive() {
    for (int round = 0; round < 400; round++) {
      boolean moved = false;
      for (RunId run : runIds) {
        Optional<MigrationRecord> current = records.find(WORKSPACE, PLAN, run)
            .await().indefinitely();
        if (current.isEmpty() || current.get().stage().terminal()) {
          continue;
        }
        moved = true;
        answerIfSwapping(run, current.get());
        conductor.advanceUntilWait(step(run), 16).await().indefinitely();
        pauseIfWaiting(run);
        maxSeenInFlight = Math.max(maxSeenInFlight, inFlight());
      }
      if (!moved) {
        return;
      }
    }
    throw new AssertionError("o lote não terminou em 400 rodadas");
  }

  private void answerIfSwapping(RunId run, MigrationRecord migrationRecord) {
    if (migrationRecord.stage() == MigrationStage.SWAP_REQUESTED) {
      conductor.answerSwap(new MigrationConductor.SwapAnswer(WORKSPACE, PLAN,
          run, true, Optional.empty(), "corr-1")).await().indefinitely();
    }
  }

  private void pauseIfWaiting(RunId run) {
    ProcessRun current = runs.get(WORKSPACE, run);
    if (current.awaits(Kind.PAUSE) && !current.isPaused()) {
      project(run, new EngineState.Paused());
    }
  }

  private MigrationBatch.Report report(MigrationBatchId batch) {
    return BatchViews.of(WORKSPACE, batches.find(WORKSPACE, batch)
        .await().indefinitely().orElseThrow(), records)
        .await().indefinitely().report();
  }

  private int inFlight() {
    int open = 0;
    for (RunId run : runIds) {
      Optional<MigrationRecord> current = records.find(WORKSPACE, PLAN, run)
          .await().indefinitely();
      if (current.isPresent() && !current.get().stage().terminal()) {
        open++;
      }
    }
    return open;
  }

  private int stagesOf(MigrationStage stage) {
    int count = 0;
    for (RunId run : runIds) {
      Optional<MigrationRecord> current = records.find(WORKSPACE, PLAN, run)
          .await().indefinitely();
      if (current.isPresent() && current.get().stage() == stage) {
        count++;
      }
    }
    return count;
  }

  private void project(RunId run, EngineState state) {
    ProcessRun current = runs.get(WORKSPACE, run);
    Change<ProcessRun> change = current.reconcile(state, new Authorship(
        WORKSPACE, Actor.system(), new IdempotencyKey("evt-" + run.value()
            + "-" + contexts),
        clock.instant()));
    runs.save(WORKSPACE, change, context(run.value())).await().indefinitely();
  }

  private CommandContext context(String key) {
    contexts++;
    return new CommandContext(Actor.system(),
        new IdempotencyKey(key + "#" + contexts), key + "#" + contexts,
        "corr-1");
  }

  private MigrationConductor.Step step(RunId run) {
    return new MigrationConductor.Step(WORKSPACE, PLAN, run, "corr-1");
  }

  private long count(String type) {
    return runs.facts().stream().filter(fact -> fact.type().equals(type))
        .count();
  }

  private long starts() {
    return engine.calls().stream().filter(call -> call.startsWith("start "))
        .count();
  }

  private static ProcessRun activeRun(RunId run) {
    StartRequest base = RunSamples.startRequest();
    StartRequest request = new StartRequest(base.workspace(), run, base.card(),
        base.board(), base.binding(), base.process(), base.milestones(),
        base.trigger(), base.cardAssignee(), base.chain());
    return ProcessRun.start(request, Optional.of(RunSamples.VERSION),
        new Authorship(WORKSPACE, Actor.system(),
            new IdempotencyKey("start-" + run.value()), RunSamples.NOW))
        .state();
  }

  private static MigrationTargets targets() {
    return (workspace, plan, correlation) -> Uni.createFrom()
        .item(new MigrationTarget(
            new ProcessRef("p-buy", 3),
            Optional.of(new PublishedVersion(
                new ProcessRef("p-buy", 3),
                "Compra", true)),
            List.of("ativo")));
  }

  /** Migrável na prévia e em todas as execuções, exceto a que muda na pausa. */
  private static MigrationReanalysis reanalysis() {
    return (workspace, plan, run, phase, correlation) -> Uni.createFrom().item(
        phase == RunMigrationAnalyzer.Phase.AFTER_PAUSE
            && run.id().equals(FAILING)
                ? new RunMigrationVerdict.NotMigratable(
                    List.of(MigrationBlock.RUN_NOT_PAUSED))
                : migratable());
  }

  private static RunMigrationVerdict migratable() {
    return new RunMigrationVerdict.Migratable(new ResumeEntry("step-in",
        "act-1", 1, List.of(), Map.of(), Map.of(), null, null, null),
        List.of(), List.of());
  }
}
