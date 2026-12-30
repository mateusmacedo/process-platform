package dev.processplatform.run.worker.adapters.in.queue;

import dev.processplatform.run.core.application.service.NoWorkspaceDeleted;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.run.core.application.service.AdvanceMigrationBatch;
import dev.processplatform.run.core.application.service.AnalyzeMigrationPlan;
import dev.processplatform.run.core.application.service.DeletedWorkspaces;
import dev.processplatform.run.core.application.service.FakeExecutionEngine;
import dev.processplatform.run.core.application.service.InMemoryMigrationAnalyses;
import dev.processplatform.run.core.application.service.InMemoryMigrationBatches;
import dev.processplatform.run.core.application.service.InMemoryMigrationPlans;
import dev.processplatform.run.core.application.service.InMemoryMigrationRecords;
import dev.processplatform.run.core.application.service.InMemoryMigrationRequests;
import dev.processplatform.run.core.application.service.InMemoryRuns;
import dev.processplatform.run.core.application.service.InMemoryWorkspaceClosures;
import dev.processplatform.run.core.application.service.MigrationConductor;
import dev.processplatform.run.core.application.service.StubWorkspaceStatus;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Intervention.Kind;
import dev.processplatform.run.core.domain.model.MigrationAnalysis;
import dev.processplatform.run.core.domain.model.MigrationAnalysisId;
import dev.processplatform.run.core.domain.model.MigrationError;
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
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.tracing.fixtures.MeasureLines;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.groups.UniAwait;

/**
 * As duas rotas de comando da migração: o tipo que cada uma atende, o corpo
 * que recusa, o registro que falta, e a repetição que não muda nada.
 */
class MigrationRoutesTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Instant AT = Instant.parse("2026-12-19T12:00:00Z");
  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final MigrationPlanId PLAN = new MigrationPlanId("plan-1");
  private static final RunId OLD = new RunId("r-1");
  private static final RunId NEW = new RunId("r-2");

  private InMemoryRuns runs;
  private InMemoryMigrationRecords records;
  private FakeExecutionEngine engine;
  private MigrationConductor conductor;

  @BeforeEach
  void setUp() {
    runs = new InMemoryRuns();
    records = new InMemoryMigrationRecords();
    engine = new FakeExecutionEngine();
    Clock clock = Clock.fixed(AT, ZoneOffset.UTC);
    conductor = new MigrationConductor(runs,
        new MigrationConductor.Tracking(records, advancerOn(records)),
        new MigrationConductor.PlanLookups(new InMemoryMigrationPlans(),
            (workspace, plan, correlation) -> Uni.createFrom()
                .failure(new IllegalStateException()),
            (workspace, plan, run, phase, correlation) -> Uni.createFrom()
                .failure(new IllegalStateException())),
        engine, clock,
        new MigrationConductor.Timings(Duration.ofMinutes(5),
            Duration.ofSeconds(30)),
        NoWorkspaceDeleted.check());
    runs.put(WORKSPACE, activeRun());
  }

  @Test
  void migrateRouteAnswersTheInternalCommandType() {
    assertEquals("run.migrate-requested.v1",
        new MigrateRunRoute(conductor).type());
  }

  @Test
  void migrateRouteRefusesABodyWithoutThePlan() {
    MigrateRunRoute route = new MigrateRunRoute(conductor);
    InboxMessage message = message("run.migrate-requested.v1",
        "{\"runId\":\"r-1\"}");

    assertThrows(MalformedMessage.class, () -> route.deliver(message));
  }

  @Test
  void migrateRouteFailsWhenTheRecordDoesNotExist() {
    MigrateRunRoute route = new MigrateRunRoute(conductor);
    InboxMessage message = message("run.migrate-requested.v1",
        "{\"planId\":\"plan-1\",\"runId\":\"r-1\"}");

    UniAwait<?> delivery = route.deliver(message).await();

    assertThrows(MigrationError.class, delivery::indefinitely);
  }

  @Test
  void migrateRouteAdvancesOneStepAndARepeatedDeliveryChangesNothing() {
    records.save(WORKSPACE, MigrationRecord.request(PLAN, Optional.empty(), OLD,
        NEW, false, Actor.system(), AT)).await().indefinitely();
    MigrateRunRoute route = new MigrateRunRoute(conductor);
    InboxMessage message = message("run.migrate-requested.v1",
        "{\"planId\":\"plan-1\",\"runId\":\"r-1\"}");

    String left = route.deliver(message).await().indefinitely();
    route.deliver(message).await().indefinitely();

    assertEquals("planId=plan-1 run=r-1 stage=PAUSING", left);
    MigrationRecord migrationRecord = records.find(WORKSPACE, PLAN, OLD)
        .await().indefinitely().orElseThrow();
    assertEquals(MigrationStage.PAUSING, migrationRecord.stage());
    assertEquals(1, runs.facts().stream()
        .filter(fact -> fact.type().equals("run.pause-requested.v1")).count());
  }

  @Test
  void analysisRouteSaysHowTheAnalysisEnded() {
    InMemoryMigrationAnalyses analyses = new InMemoryMigrationAnalyses();
    analyses.save(WORKSPACE,
        new MigrationAnalysis(new MigrationAnalysisId("an-1"), PLAN,
            MigrationAnalysis.Status.DONE, List.of(), Optional.empty(),
            Revision.unsaved(), AT))
        .await().indefinitely();
    RunAnalysisRequestedRoute route = new RunAnalysisRequestedRoute(
        new AnalyzeMigrationPlan(analyses, new InMemoryMigrationPlans(), runs,
            (workspace, plan, run, phase, correlation) -> Uni.createFrom()
                .failure(new IllegalStateException()),
            Clock.fixed(AT, ZoneOffset.UTC)));

    String left = route.deliver(message(route.type(),
        "{\"planId\":\"plan-1\",\"analysisId\":\"an-1\"}")).await()
        .indefinitely();

    assertEquals("run.analysis-requested.v1", route.type());
    assertEquals("analysisId=an-1 status=DONE runs=0", left);
  }

  @Test
  void swapRouteAnswersTheBoardReplyType() {
    assertEquals("card.run-swapped.v1", new RunSwappedRoute(conductor).type());
  }

  @Test
  void swapRouteRefusesABodyWithoutTheResult() {
    RunSwappedRoute route = new RunSwappedRoute(conductor);
    InboxMessage message = message("card.run-swapped.v1",
        "{\"migrationId\":\"plan-1\",\"fromRunId\":\"r-1\"}");

    assertThrows(MalformedMessage.class, () -> route.deliver(message));
  }

  @Test
  void swappedReplyMovesTheRecordToSwappedAndARepeatChangesNothing() {
    saveAt(MigrationStage.SWAP_REQUESTED);
    RunSwappedRoute route = new RunSwappedRoute(conductor);
    InboxMessage message = message("card.run-swapped.v1",
        "{\"migrationId\":\"plan-1\",\"fromRunId\":\"r-1\",\"result\":\"swapped\"}");

    route.deliver(message).await().indefinitely();
    route.deliver(message).await().indefinitely();

    assertEquals(MigrationStage.SWAPPED, stage());
  }

  @Test
  void keepsTheKeysOfTheMessageWhenTheMigrationIsLeftToTheReconciler() {
    saveAt(MigrationStage.SWAP_REQUESTED);
    InboxMessage message = message("card.run-swapped.v1",
        "{\"migrationId\":\"plan-1\",\"fromRunId\":\"r-1\",\"result\":\"swapped\"}");

    try (CapturedLog log = CapturedLog.of(RunSwappedRoute.class)) {
      String left = new RunSwappedRoute(conductor).deliver(message).await()
          .indefinitely();

      assertEquals(InboxRoute.OWN_LINE, left);
      log.assertCorrelated("Migração segue pelo reconciliador",
          message.workspaceId(), message.context().correlationId());
    }
  }

  @Test
  void refusedReplyAbortsTheMigrationWithTheBoardReason() {
    saveAt(MigrationStage.SWAP_REQUESTED);
    RunSwappedRoute route = new RunSwappedRoute(conductor);
    InboxMessage message = message("card.run-swapped.v1",
        "{\"migrationId\":\"plan-1\",\"fromRunId\":\"r-1\",\"result\":\"refused\","
            + "\"reason\":\"milestones_unmapped\"}");

    String left = route.deliver(message).await().indefinitely();

    assertEquals("planId=plan-1 run=r-1 stage=ABORTED", left);
    assertEquals(MigrationStage.ABORTED, stage());
    assertEquals(Optional.of("board_refused:milestones_unmapped"),
        records.find(WORKSPACE, PLAN, OLD).await().indefinitely()
            .orElseThrow().reason());
  }

  @Test
  void migrateRouteCountsTheRefusalOnlyInTheDeliveryThatEndsTheMigration() {
    saveAt(MigrationStage.SWAPPED);
    closeOldRun();
    MigrateRunRoute route = new MigrateRunRoute(conductorOfADeletedWorkspace());
    InboxMessage message = message("run.migrate-requested.v1",
        "{\"planId\":\"plan-1\",\"runId\":\"r-1\"}");

    assertRefusalCountedOnce(route, message);
  }

  @Test
  void swapRouteCountsTheRefusalOnlyInTheDeliveryThatEndsTheMigration() {
    saveAt(MigrationStage.SWAP_REQUESTED);
    closeOldRun();
    RunSwappedRoute route = new RunSwappedRoute(conductorOfADeletedWorkspace());
    InboxMessage message = message("card.run-swapped.v1",
        "{\"migrationId\":\"plan-1\",\"fromRunId\":\"r-1\",\"result\":\"swapped\"}");

    assertRefusalCountedOnce(route, message);
  }

  private void assertRefusalCountedOnce(InboxRoute route,
      InboxMessage message) {
    List<String> refusal = List.of(
        "Effect refused: workspace deleted effect=run workspaceId=w-1");
    try (CapturedLog log = CapturedLog.of(DeletedWorkspaceMessages.class);
        MeasureLines measures = MeasureLines.capture()) {
      route.deliver(message).await().indefinitely();

      assertEquals(MigrationStage.FAILED, stage());
      assertEquals(refusal, log.messages());
      assertEquals(1, measures.of("DeletedWorkspaceRefusals").size());

      route.deliver(message).await().indefinitely();

      assertEquals(refusal, log.messages());
      assertEquals(1, measures.of("DeletedWorkspaceRefusals").size());
    }
  }

  private void closeOldRun() {
    Authorship by = new Authorship(WORKSPACE, Actor.system(),
        new IdempotencyKey("evt-closed"), AT);
    runs.put(WORKSPACE, activeRun().reconcile(
        new EngineState.Closed(Closing.Cause.FAILED, Optional.empty(),
            Optional.of("motor")),
        by).state());
  }

  private MigrationConductor conductorOfADeletedWorkspace() {
    ProcessRef from = new ProcessRef("p-buy", 2);
    ProcessRef to = new ProcessRef("p-buy", 3);
    InMemoryMigrationPlans plans = new InMemoryMigrationPlans();
    plans.save(WORKSPACE, new MigrationPlan(PLAN, WORKSPACE, from, to,
        Map.of(), Revision.unsaved(), Actor.system(), AT))
        .await().indefinitely();
    StubWorkspaceStatus status = new StubWorkspaceStatus();
    status.deleted();
    return new MigrationConductor(runs,
        new MigrationConductor.Tracking(records, advancerOn(records)),
        new MigrationConductor.PlanLookups(plans,
            (workspace, plan, correlation) -> Uni.createFrom().item(
                new MigrationTarget(to,
                    Optional.of(new PublishedVersion(to, "Compras", true)),
                    List.of("ativo"))),
            (workspace, plan, run, phase, correlation) -> Uni.createFrom()
                .failure(new IllegalStateException())),
        engine, Clock.fixed(AT, ZoneOffset.UTC),
        new MigrationConductor.Timings(Duration.ofMinutes(5),
            Duration.ofSeconds(30)),
        new DeletedWorkspaces(new InMemoryWorkspaceClosures(), status));
  }

  private MigrationStage stage() {
    return records.find(WORKSPACE, PLAN, OLD).await().indefinitely()
        .orElseThrow().stage();
  }

  private void saveAt(MigrationStage stage) {
    records.save(WORKSPACE,
        new MigrationRecord(PLAN, Optional.empty(), OLD, NEW,
            stage, Optional.empty(), true, Actor.system(), Optional.empty(),
            Revision.unsaved(), AT, AT))
        .await().indefinitely();
  }

  private static InboxMessage message(String type, String body) {
    String raw = "{\"detail-type\":\"" + type + "\",\"detail\":{\"type\":\""
        + type
        + "\",\"eventId\":\"evt-1\",\"workspaceId\":\"w-1\",\"actor\":\"system\","
        + "\"correlationId\":\"corr-1\",\"body\":" + body + "}}";
    return InboxMessage.parse(JSON, raw);
  }

  private static ProcessRun activeRun() {
    ProcessRef process = new ProcessRef("p-buy", 2);
    StartRequest request = new StartRequest(WORKSPACE, OLD, new CardId("c-1"),
        new BoardId("b-1"), new BindingRef("k-buy", 1), process, List.of(),
        Trigger.COLUMN, Optional.empty());
    return ProcessRun.start(request,
        Optional.of(new PublishedVersion(process, "Compras", true)),
        new Authorship(WORKSPACE, Actor.system(),
            new IdempotencyKey("evt-start"),
            AT))
        .state();
  }

  @Test
  void oneDeliveryRunsTheStepsUntilThePauseIsRequested() {
    records.save(WORKSPACE, MigrationRecord.request(PLAN, Optional.empty(), OLD,
        NEW, false, Actor.system(), AT)).await().indefinitely();

    new MigrateRunRoute(conductor).deliver(message("run.migrate-requested.v1",
        "{\"planId\":\"plan-1\",\"runId\":\"r-1\"}")).await().indefinitely();

    assertEquals(MigrationStage.PAUSING, stage());
    assertTrue(runs.get(WORKSPACE, OLD).awaits(Kind.PAUSE));
  }

  private static AdvanceMigrationBatch advancerOn(
      InMemoryMigrationRecords records) {
    InMemoryMigrationBatches batches = new InMemoryMigrationBatches();
    InMemoryMigrationAnalyses analyses = new InMemoryMigrationAnalyses();
    return new AdvanceMigrationBatch(batches, records, analyses,
        new InMemoryMigrationRequests(analyses, batches, records),
        Clock.fixed(AT, ZoneOffset.UTC));
  }
}
