package dev.processplatform.run.worker.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.application.service.ActivateStartSubscriptions;
import dev.processplatform.run.core.application.service.AdvanceMigrationBatch;
import dev.processplatform.run.core.application.service.DeletedWorkspaces;
import dev.processplatform.run.core.application.service.FakeExecutionEngine;
import dev.processplatform.run.core.application.service.FakeStartTimers;
import dev.processplatform.run.core.application.service.InMemoryMigrationAnalyses;
import dev.processplatform.run.core.application.service.InMemoryMigrationBatches;
import dev.processplatform.run.core.application.service.InMemoryMigrationPlans;
import dev.processplatform.run.core.application.service.InMemoryMigrationRecords;
import dev.processplatform.run.core.application.service.InMemoryMigrationRequests;
import dev.processplatform.run.core.application.service.InMemoryProcessVersions;
import dev.processplatform.run.core.application.service.InMemoryRuns;
import dev.processplatform.run.core.application.service.InMemoryStartSubscriptions;
import dev.processplatform.run.core.application.service.InMemoryWorkspaceClosures;
import dev.processplatform.run.core.application.service.MigrationConductor;
import dev.processplatform.run.core.application.service.RecordChildRun;
import dev.processplatform.run.core.application.service.RecordRunStart;
import dev.processplatform.run.core.application.service.StubWorkspaceStatus;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.ChildStart;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.MigrationStage;
import dev.processplatform.run.core.domain.model.MigrationTarget;
import dev.processplatform.run.core.domain.model.ParentRun;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunMigrationVerdict;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.StartableProcess;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MigrationReanalysis;
import dev.processplatform.run.core.domain.port.out.MigrationTargets;
import dev.processplatform.run.core.domain.port.out.StartableProcesses;
import io.smallrye.mutiny.Uni;

/**
 * A ligação de produção confere o workspace: cada caso de uso montado pela raiz
 * de composição recusa o efeito quando o {@code access} diz que ele foi
 * excluído.
 */
class DeletedWorkspaceWiringTest {

  private static final Duration WAIT = Duration.ofSeconds(5);
  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final ProcessRef FROM = new ProcessRef("p-buy", 2);
  private static final ProcessRef TO = new ProcessRef("p-buy", 3);
  private static final RunId RUN = new RunId("r-1");
  private static final RunId NEW_RUN = new RunId("r-2");
  private static final Instant NOW = Instant.parse("2026-12-17T12:00:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  private final UseCases useCases = new UseCases();
  private final InMemoryRuns runs = new InMemoryRuns();
  private final InMemoryProcessVersions versions = new InMemoryProcessVersions();
  private final FakeExecutionEngine engine = new FakeExecutionEngine();
  private final StubWorkspaceStatus status = new StubWorkspaceStatus();
  private final DeletedWorkspaces deleted = useCases
      .deletedWorkspaces(new InMemoryWorkspaceClosures(), status);

  private static StartRequest startRequest() {
    return new StartRequest(WORKSPACE, RUN, new CardId("c-1"),
        new BoardId("b-1"), new BindingRef("k-buy", 3), FROM,
        List.of("Em análise"), Trigger.COLUMN, Optional.empty());
  }

  private static CommandContext context(String key) {
    return new CommandContext(Actor.system(), new IdempotencyKey(key),
        "hash-" + key, "corr-1");
  }

  private static void assertRefused(Uni<?> effect) {
    RunError refusal = assertThrows(RunError.class,
        () -> await(effect));

    assertEquals(RunError.Code.WORKSPACE_DELETED, refusal.code());
  }

  @Test
  void theRecordOfAStartCreatesNoRun() {
    versions.publish(WORKSPACE, new PublishedVersion(FROM, "Compras", true));
    status.deleted();

    assertRefused(useCases
        .recordRunStart(runs, versions, engine, CLOCK, deleted)
        .execute(new RecordRunStart.Command(
            startRequest(), context("evt-start"))));

    assertEquals(0, runs.writes());
  }

  @Test
  void theRecordOfAChildCreatesNoRun() {
    ActivationId activation = new ActivationId("token-1");
    status.deleted();

    assertRefused(useCases.recordChildRun(runs, versions, CLOCK, deleted)
        .execute(
            new RecordChildRun.Command(
                new ChildStart(WORKSPACE, RunId.childOf(RUN, activation),
                    new ParentRun(RUN, activation),
                    new ProcessRef("p-pay", 3)),
                context("child"))));

    assertNull(runs.get(WORKSPACE, RunId.childOf(RUN, activation)));
  }

  @Test
  void theActivationOfABindingSubscribesNothing() {
    StartableProcesses processes = mock(StartableProcesses.class);
    when(processes.find(any(), any(), any())).thenReturn(
        Uni.createFrom().item(Optional.of(mock(StartableProcess.class))));
    InMemoryStartSubscriptions subscriptions = new InMemoryStartSubscriptions();
    FakeStartTimers timers = new FakeStartTimers();
    status.deleted();

    assertRefused(useCases
        .activateStartSubscriptions(subscriptions, processes, timers,
            mock(ExpressionEngine.class), deleted)
        .execute(new ActivateStartSubscriptions.Command(WORKSPACE,
            new BoardId("b-1"), new BindingRef("k-buy", 3), FROM, true, NOW,
            "corr-1")));

    assertEquals(List.of(), timers.taken());
  }

  @Test
  void theMigrationConductorCreatesNoRunOnTheTargetVersion() {
    InMemoryMigrationRecords records = new InMemoryMigrationRecords();
    MigrationConductor conductor = conductor(records);
    seedMigration(records);
    MigrationConductor.Step step = new MigrationConductor.Step(WORKSPACE,
        new MigrationPlanId("plan-1"), RUN, "corr-1");
    conductor.advance(step).await().atMost(WAIT);
    projectPaused();
    conductor.advance(step).await().atMost(WAIT);
    conductor.advance(step).await().atMost(WAIT);
    conductor.advance(step).await().atMost(WAIT);
    conductor.answerSwap(new MigrationConductor.SwapAnswer(WORKSPACE,
        step.plan(), RUN, true, Optional.empty(), "corr-1")).await()
        .atMost(WAIT);
    status.deleted();

    conductor.advance(step).await().atMost(WAIT);
    conductor.advance(step).await().atMost(WAIT);

    MigrationRecord stored = records.find(WORKSPACE, step.plan(), RUN).await()
        .atMost(WAIT).orElseThrow();
    assertEquals(MigrationStage.FAILED, stored.stage());
    assertEquals(Optional.of("workspace_deleted"), stored.reason());
    assertNull(runs.get(WORKSPACE, NEW_RUN));
  }

  private MigrationConductor conductor(InMemoryMigrationRecords records) {
    InMemoryMigrationPlans plans = new InMemoryMigrationPlans();
    plans.save(WORKSPACE, new MigrationPlan(new MigrationPlanId("plan-1"),
        WORKSPACE, FROM, TO, Map.of(), Revision.unsaved(), Actor.system(), NOW))
        .await().atMost(WAIT);
    MigrationTargets targets = (workspace, plan, correlation) -> Uni
        .createFrom().item(new MigrationTarget(TO,
            Optional.of(new PublishedVersion(TO, "Compra", true)),
            List.of("ativo")));
    RunMigrationVerdict verdict = new RunMigrationVerdict.Migratable(
        new ResumeEntry("step-in", "act-1", 1, List.of(), Map.of(), Map.of(),
            null, null, null),
        List.of(), List.of());
    MigrationReanalysis reanalysis = (workspace, plan, run, phase,
        correlation) -> Uni.createFrom().item(verdict);
    InMemoryMigrationBatches batches = new InMemoryMigrationBatches();
    InMemoryMigrationAnalyses analyses = new InMemoryMigrationAnalyses();
    AdvanceMigrationBatch advancer = new AdvanceMigrationBatch(batches,
        records, analyses, new InMemoryMigrationRequests(analyses, batches,
            new InMemoryMigrationRecords()),
        CLOCK);
    MigrationSettings settings = mock(MigrationSettings.class);
    when(settings.pauseTimeout()).thenReturn(Duration.ofMinutes(5));
    when(settings.swapResendAfter()).thenReturn(Duration.ofSeconds(30));
    return useCases.migrationConductor(runs,
        useCases.migrationTracking(records, advancer),
        new MigrationConductor.PlanLookups(plans, targets, reanalysis), engine,
        CLOCK, settings, deleted);
  }

  private void seedMigration(InMemoryMigrationRecords records) {
    ProcessRun active = ProcessRun.start(startRequest(),
        Optional.of(new PublishedVersion(FROM, "Compras", true)),
        new Authorship(WORKSPACE, Actor.system(),
            new IdempotencyKey("evt-start"), NOW))
        .state();
    runs.put(WORKSPACE, active);
    records.save(WORKSPACE, MigrationRecord.request(
        new MigrationPlanId("plan-1"), Optional.empty(), RUN, NEW_RUN, false,
        Actor.system(), NOW, Optional.empty())).await().atMost(WAIT);
  }

  private void projectPaused() {
    ProcessRun current = runs.get(WORKSPACE, RUN);
    runs.save(WORKSPACE, current.reconcile(new EngineState.Paused(),
        new Authorship(WORKSPACE, Actor.system(),
            new IdempotencyKey("evt-projection"), NOW)),
        context("evt-projection")).await().atMost(WAIT);
  }

  private static <T> T await(Uni<T> pending) {
    return pending.await().atMost(WAIT);
  }
}
