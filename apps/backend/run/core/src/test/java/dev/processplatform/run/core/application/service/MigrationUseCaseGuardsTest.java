package dev.processplatform.run.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.CommandRequest;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.MigrationAnalysis;
import dev.processplatform.run.core.domain.model.MigrationAnalysisId;
import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationBatch.Report;
import dev.processplatform.run.core.domain.model.MigrationBatchId;
import dev.processplatform.run.core.domain.model.MigrationError;
import dev.processplatform.run.core.domain.model.MigrationNodeMap;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.MigrationStage;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunMigrationVerdict;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** Os caminhos de recusa e de leitura dos casos de uso de migração. */
class MigrationUseCaseGuardsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final MigrationPlanId PLAN = new MigrationPlanId("plan-1");
  private static final MigrationBatchId BATCH = new MigrationBatchId("b-1");
  private static final ProcessRef FROM = new ProcessRef("p-buy", 1);
  private static final ProcessRef TO = new ProcessRef("p-buy", 2);
  private static final Instant AT = Instant.parse("2026-12-19T12:00:00Z");
  private static final CommandRequest COMMAND = new CommandRequest(
      new IdempotencyKey("k-1"), "hash-1", "corr-1");

  private Clock clock;
  private FakeGrants grants;
  private InMemoryMigrationPlans plans;
  private InMemoryProcessGraphs graphs;
  private InMemoryMigrationAnalyses analyses;
  private InMemoryMigrationBatches batches;
  private InMemoryMigrationRecords records;
  private InMemoryMigrationRequests requests;

  private static MigrationKey newKey() {
    return new MigrationKey(new dev.processplatform.idempotency.IdempotencyKey(
        UUID.randomUUID().toString()), "hash", () -> {
        });
  }

  @BeforeEach
  void setUp() {
    clock = Clock.fixed(AT, ZoneOffset.UTC);
    grants = new FakeGrants().allow(WORKSPACE, RunPermission.MIGRATE);
    plans = new InMemoryMigrationPlans();
    graphs = new InMemoryProcessGraphs();
    analyses = new InMemoryMigrationAnalyses();
    batches = new InMemoryMigrationBatches();
    records = new InMemoryMigrationRecords();
    requests = new InMemoryMigrationRequests(analyses, batches, records);
    graphs.put(FROM, graph());
    graphs.put(TO, graph());
  }

  private static Graph graph() {
    return Graph.of(List.of(Node.of("t1", NodeKind.TASK, "Tarefa")), List.of());
  }

  private static Throwable failureOf(Uni<?> uni) {
    return assertThrows(Throwable.class, () -> uni.await().indefinitely());
  }

  private static RunMigrationVerdict migratable() {
    return new RunMigrationVerdict.Migratable(new ResumeEntry("step-in",
        "act-1", 1, List.of(), Map.of(), Map.of(), null, null, null),
        List.of(), List.of());
  }

  private MigrationPlan plan() {
    return plans.save(WORKSPACE, MigrationPlan.create(PLAN, WORKSPACE, FROM,
        TO, graph(), graph(), Actor.system(), AT)).await().indefinitely();
  }

  private void analysis(MigrationAnalysis.Status status, RunId run) {
    analyses.save(WORKSPACE, new MigrationAnalysis(new MigrationAnalysisId(
        "an-1"), PLAN, status,
        List.of(new MigrationAnalysis.Entry(run,
            Revision.unsaved(), migratable())),
        Revision.unsaved(), AT))
        .await().indefinitely();
  }

  private void saveRecord(RunId run, MigrationStage stage, String reason) {
    Optional<MigrationRecord> existing = records.find(WORKSPACE, PLAN, run)
        .await().indefinitely();
    MigrationRecord next = existing.isPresent()
        ? existing.get().end(stage, reason, AT)
        : new MigrationRecord(PLAN, Optional.of(BATCH), run,
            new RunId(run.value() + "-n"), stage, Optional.empty(), false,
            Actor.system(), Optional.ofNullable(reason), Revision.unsaved(),
            AT, AT);
    records.save(WORKSPACE, next).await().indefinitely();
  }

  private Uni<MigrationBatch> start(List<RunId> runs, Optional<Integer> max) {
    return new StartMigrationBatch(grants, plans, analyses, batches, records,
        requests, clock).execute(WORKSPACE, PLAN,
            new StartMigrationBatch.Request(new MigrationAnalysisId("an-1"),
                runs,
                max, Optional.empty()),
            COMMAND);
  }

  @Test
  void startRefusesAnUnknownPlan() {
    analysis(MigrationAnalysis.Status.DONE, new RunId("r-1"));

    Throwable failure = failureOf(start(List.of(new RunId("r-1")),
        Optional.empty()));

    assertEquals("not_found", ((RunError) failure).code().value());
  }

  @Test
  void startRefusesAnUnknownAnalysis() {
    plan();

    Throwable failure = failureOf(start(List.of(new RunId("r-1")),
        Optional.empty()));

    assertEquals("not_found", ((RunError) failure).code().value());
  }

  @Test
  void startRefusesAnAnalysisStillRunning() {
    plan();
    analysis(MigrationAnalysis.Status.RUNNING, new RunId("r-1"));

    Throwable failure = failureOf(start(List.of(new RunId("r-1")),
        Optional.empty()));

    assertEquals(MigrationError.Code.ANALYSIS_STALE,
        ((MigrationError) failure).code());
  }

  @Test
  void startRefusesAnEmptyRunList() {
    plan();
    analysis(MigrationAnalysis.Status.DONE, new RunId("r-1"));

    Throwable failure = failureOf(start(List.of(), Optional.empty()));

    assertEquals(MigrationError.Code.INVALID_INPUT,
        ((MigrationError) failure).code());
  }

  @Test
  void startRefusesARunThatAlreadyHasAMigration() {
    plan();
    analysis(MigrationAnalysis.Status.DONE, new RunId("r-1"));
    saveRecord(new RunId("r-1"), MigrationStage.PREPARED, null);

    Throwable failure = failureOf(start(List.of(new RunId("r-1")),
        Optional.empty()));

    assertEquals("migration_in_progress", ((RunError) failure).code().value());
  }

  @Test
  void startRefusesABatchAboveTheItemLimit() {
    plan();
    analysis(MigrationAnalysis.Status.DONE, new RunId("r-1"));

    Throwable failure = failureOf(start(List.of(new RunId("r-1")),
        Optional.of(MigrationBatch.ABSOLUTE_MAX_ITEMS + 1)));

    assertInstanceOf(MigrationError.class, failure);
  }

  @Test
  void createRefusesAMapWithAnUnknownSourceNode() {
    Throwable failure = failureOf(new CreateMigrationPlan(grants, plans, graphs,
        plans.receipts(), clock).execute(WORKSPACE, PLAN, FROM, TO,
            Optional.of(Map.of("nao-existe", "t1")), newKey()));

    assertEquals(MigrationError.Code.PLAN_INVALID,
        ((MigrationError) failure).code());
  }

  @Test
  void createKeepsAValidMap() {
    MigrationPlan created = new CreateMigrationPlan(grants, plans, graphs,
        plans.receipts(), clock).execute(WORKSPACE, PLAN, FROM, TO,
            Optional.of(Map.of("t1", "t1")), newKey())
        .await().indefinitely();

    assertEquals(Map.of("t1", "t1"), created.nodeMap());
  }

  @Test
  void theMapCheckRefusesAnUnknownTargetNode() {
    Map<String, String> unknownTarget = Map.of("t1", "nao-existe");
    Graph graph = graph();
    MigrationError failure = assertThrows(MigrationError.class,
        () -> MigrationNodeMap.checked(unknownTarget, graph, graph));

    assertEquals(MigrationError.Code.PLAN_INVALID, failure.code());
  }

  @Test
  void updateRefusesAnUnknownPlan() {
    Throwable failure = failureOf(new UpdateMigrationPlan(grants, plans, graphs,
        plans.receipts(), clock).execute(WORKSPACE, PLAN, Revision.unsaved(),
            Map.of("t1", "t1"), newKey()));

    assertEquals("not_found", ((RunError) failure).code().value());
  }

  @Test
  void updateRefusesWhenAVersionOfThePlanIsGone() {
    plan();
    graphs.clear();

    Throwable failure = failureOf(new UpdateMigrationPlan(grants, plans, graphs,
        plans.receipts(), clock).execute(WORKSPACE, PLAN, Revision.unsaved(),
            Map.of("t1", "t1"), newKey()));

    assertEquals("not_found", ((RunError) failure).code().value());
  }

  @Test
  void readsRefuseAnUnknownPlanAndAnAnalysisOfAnotherPlan() {
    plan();
    analyses.save(WORKSPACE, new MigrationAnalysis(new MigrationAnalysisId(
        "an-2"), new MigrationPlanId("outro"), MigrationAnalysis.Status.DONE,
        List.of(), Revision.unsaved(), AT)).await().indefinitely();

    Throwable noPlan = failureOf(new GetMigrationPlan(grants, plans).execute(
        WORKSPACE, new MigrationPlanId("nao-existe")));
    Throwable otherPlan = failureOf(new GetMigrationAnalysis(grants, analyses)
        .execute(WORKSPACE, PLAN, new MigrationAnalysisId("an-2")));

    assertEquals("not_found", ((RunError) noPlan).code().value());
    assertEquals("not_found", ((RunError) otherPlan).code().value());
  }

  @Test
  void requestAnalysisRefusesAnUnknownPlan() {
    Throwable failure = failureOf(new RequestMigrationAnalysis(grants, plans,
        analyses, requests, clock).execute(WORKSPACE, PLAN, COMMAND));

    assertEquals("not_found", ((RunError) failure).code().value());
  }

  @Test
  void cancelRefusesAnUnknownBatchAndKeepsACancelledOneCancelled() {
    plan();
    analysis(MigrationAnalysis.Status.DONE, new RunId("r-1"));
    MigrationBatch started = start(List.of(new RunId("r-1")),
        Optional.empty()).await().indefinitely();
    CancelMigrationBatch cancel = new CancelMigrationBatch(grants, batches,
        records,
        batches.receipts(), clock);

    Throwable unknown = failureOf(cancel.execute(WORKSPACE,
        new MigrationBatchId("nao-existe"), newKey()));
    cancel.execute(WORKSPACE, started.id(), newKey()).await().indefinitely();
    var again = cancel.execute(WORKSPACE, started.id(), newKey()).await()
        .indefinitely();

    assertEquals("not_found", ((RunError) unknown).code().value());
    assertTrue(again.batch().cancelled());
  }

  @Test
  void getReportsAFailedItemWithItsReason() {
    plan();
    analysis(MigrationAnalysis.Status.DONE, new RunId("r-1"));
    MigrationBatch started = start(List.of(new RunId("r-1")),
        Optional.empty()).await().indefinitely();
    saveRecord(new RunId("r-1"), MigrationStage.FAILED, "recusada");

    var view = new GetMigrationBatch(grants, batches, records).execute(
        WORKSPACE, started.id()).await().indefinitely();

    assertEquals(1, view.report().failed());
    assertEquals("recusada", view.report().failures().get(0).reason());
  }

  @Test
  void getRefusesAnUnknownBatch() {
    Throwable failure = failureOf(new GetMigrationBatch(grants, batches,
        records).execute(WORKSPACE, new MigrationBatchId("nao-existe")));

    assertEquals("not_found", ((RunError) failure).code().value());
  }

  @Test
  void aBatchCancelWithAStaleRevisionIsRefused() {
    MigrationBatch created = MigrationBatch.create(BATCH, PLAN,
        new MigrationAnalysisId("an-1"), List.of(new RunId("r-1")), 5, 2,
        Actor.system(), AT);

    Revision stale = new Revision(5);
    Throwable failure = assertThrows(MigrationError.class,
        () -> created.cancel(stale));

    assertEquals(MigrationError.Code.TRANSITION_REFUSED,
        ((MigrationError) failure).code());
  }

  @Test
  void aBatchReportIsFinishedOnlyWhenNothingIsPendingOrRunning() {
    assertTrue(new Report(1, 0, 0, 0, 0, List.of()).finished());
    assertFalse(new Report(0, 0, 0, 1, 0, List.of()).finished());
    assertFalse(new Report(0, 0, 0, 0, 1, List.of()).finished());
  }
}
