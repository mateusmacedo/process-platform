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
import dev.processplatform.run.core.domain.model.CommandRequest;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.MigrationAnalysis;
import dev.processplatform.run.core.domain.model.MigrationAnalysisId;
import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationBatchId;
import dev.processplatform.run.core.domain.model.MigrationError;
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

class MigrationRequestsUseCasesTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final MigrationPlanId PLAN = new MigrationPlanId("plan-1");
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

  private static <T> Throwable failureOf(Uni<T> uni) {
    return assertThrows(Throwable.class, () -> uni.await().indefinitely());
  }

  private static MigrationKey newKey() {
    return new MigrationKey(new dev.processplatform.idempotency.IdempotencyKey(
        UUID.randomUUID().toString()), "hash", () -> {
        });
  }

  private MigrationPlan createPlan() {
    return new CreateMigrationPlan(grants, plans, graphs,
        plans.receipts(), clock)
        .execute(WORKSPACE, PLAN, FROM, TO, Optional.empty(), newKey())
        .await().indefinitely();
  }

  private MigrationAnalysis finishedAnalysis(List<RunId> runs,
      boolean migratable) {
    List<MigrationAnalysis.Entry> entries = runs.stream()
        .map(run -> new MigrationAnalysis.Entry(run, Revision.unsaved(),
            migratable
                ? verdict()
                : new RunMigrationVerdict.NotMigratable(
                    List.of())))
        .toList();
    MigrationAnalysis done = new MigrationAnalysis(
        new MigrationAnalysisId("an-1"), PLAN, MigrationAnalysis.Status.DONE,
        entries, Revision.unsaved(), AT);
    return analyses.save(WORKSPACE, done).await().indefinitely();
  }

  private static RunMigrationVerdict verdict() {
    return new RunMigrationVerdict.Migratable(new ResumeEntry("step-in",
        "act-1", 1, List.of(), Map.of(), Map.of(), null, null, null),
        List.of(), List.of());
  }

  @Test
  void createsThePlanWithTheInitialMapFromTheSameNodeIds() {
    MigrationPlan plan = createPlan();

    assertEquals(Map.of("t1", "t1"), plan.nodeMap());
    assertEquals(Revision.unsaved(), plan.revision());
  }

  @Test
  void refusesAPlanWhoseVersionDoesNotExist() {
    Throwable failure = failureOf(new CreateMigrationPlan(grants, plans, graphs,
        plans.receipts(), clock).execute(WORKSPACE, PLAN,
            new ProcessRef("p-buy", 9), TO, Optional.empty(), newKey()));

    assertInstanceOf(MigrationError.class, failure);
  }

  @Test
  void refusesAPlanWithoutTheMigratePermission() {
    FakeGrants none = new FakeGrants();

    Throwable failure = failureOf(new CreateMigrationPlan(none, plans, graphs,
        plans.receipts(), clock)
        .execute(WORKSPACE, PLAN, FROM, TO, Optional.empty(), newKey()));

    assertInstanceOf(RunError.class, failure);
  }

  @Test
  void updateRefusesAStaleRevision() {
    createPlan();

    Throwable failure = failureOf(new UpdateMigrationPlan(grants, plans, graphs,
        plans.receipts(), clock).execute(WORKSPACE, PLAN, new Revision(7),
            Map.of("t1", "t1"), newKey()));

    assertInstanceOf(MigrationError.class, failure);
  }

  @Test
  void updateMovesTheRevisionWhenTheReadRevisionIsCurrent() {
    createPlan();

    MigrationPlan updated = new UpdateMigrationPlan(grants, plans, graphs,
        plans.receipts(), clock).execute(WORKSPACE, PLAN, Revision.unsaved(),
            Map.of("t1", "t1"), newKey())
        .await().indefinitely();

    assertEquals(Revision.unsaved().next(), updated.revision());
  }

  @Test
  void requestAnalysisWritesTheHeaderAndReplaysTheSameKey() {
    createPlan();
    var first = new RequestMigrationAnalysis(grants, plans, analyses, requests,
        clock).execute(WORKSPACE, PLAN, COMMAND).await().indefinitely();
    var again = new RequestMigrationAnalysis(grants, plans, analyses, requests,
        clock).execute(WORKSPACE, PLAN, COMMAND).await().indefinitely();

    assertEquals(MigrationAnalysis.Status.RUNNING, first.status());
    assertEquals(first.id(), again.id());
  }

  @Test
  void startBatchRefusesARunTheAnalysisDidNotMark() {
    createPlan();
    finishedAnalysis(List.of(new RunId("r-1")), false);

    Throwable failure = failureOf(startBatch(List.of(new RunId("r-1")),
        new MigrationAnalysisId("an-1")));

    assertInstanceOf(RunError.class, failure);
    assertEquals("run_not_migratable",
        ((RunError) failure).code().value());
  }

  @Test
  void startBatchSendsOnlyTheFirstRunsThatFitInFlight() {
    createPlan();
    List<RunId> runs = List.of(new RunId("r-1"), new RunId("r-2"),
        new RunId("r-3"));
    finishedAnalysis(runs, true);

    MigrationBatch batch = startBatch(runs, new MigrationAnalysisId("an-1"),
        Optional.of(2)).await().indefinitely();

    assertEquals(runs, batch.runs());
    assertEquals(List.of(new RunId("r-1"), new RunId("r-2")),
        requests.sent());
    assertFalse(records.find(WORKSPACE, PLAN, new RunId("r-3"))
        .await().indefinitely().isPresent());
  }

  @Test
  void startBatchReplaysTheSameKeyAndRefusesADifferentRunList() {
    createPlan();
    finishedAnalysis(List.of(new RunId("r-1"), new RunId("r-2")), true);
    startBatch(List.of(new RunId("r-1")), new MigrationAnalysisId("an-1"))
        .await().indefinitely();

    MigrationBatch again = startBatch(List.of(new RunId("r-1")),
        new MigrationAnalysisId("an-1")).await().indefinitely();
    Throwable other = failureOf(startBatch(List.of(new RunId("r-2")),
        new MigrationAnalysisId("an-1")));

    assertEquals(List.of(new RunId("r-1")), again.runs());
    assertEquals("idempotency_key_reused", ((RunError) other).code().value());
  }

  @Test
  void cancelAbortsEveryItemWhoseRecordHasNotStarted() {
    createPlan();
    finishedAnalysis(List.of(new RunId("r-1"), new RunId("r-2")), true);
    startBatch(List.of(new RunId("r-1"), new RunId("r-2")),
        new MigrationAnalysisId("an-1"), Optional.of(1)).await().indefinitely();

    var view = new CancelMigrationBatch(grants, batches, records,
        batches.receipts(), clock)
        .execute(WORKSPACE, batchId(), newKey()).await().indefinitely();

    assertTrue(view.batch().cancelled());
    assertEquals(2, view.report().cancelled());
    assertEquals(0, view.report().pending());
    MigrationRecord sent = records.find(WORKSPACE, PLAN, new RunId("r-1"))
        .await().indefinitely().orElseThrow();
    assertEquals(MigrationStage.ABORTED, sent.stage());
    assertEquals(MigrationBatch.CANCELLED_REASON, sent.reason().orElseThrow());
    assertFalse(records.find(WORKSPACE, PLAN, new RunId("r-2"))
        .await().indefinitely().isPresent());
    assertFalse(view.items().isEmpty());
  }

  private MigrationBatchId batchId() {
    return MigrationIds.batch(WORKSPACE, PLAN, new IdempotencyKey("k-1"));
  }

  private Uni<MigrationBatch> startBatch(List<RunId> runs,
      MigrationAnalysisId analysis) {
    return startBatch(runs, analysis, Optional.empty());
  }

  private Uni<MigrationBatch> startBatch(List<RunId> runs,
      MigrationAnalysisId analysis, Optional<Integer> maxInFlight) {
    return new StartMigrationBatch(grants, plans, analyses, batches, records,
        requests, clock).execute(WORKSPACE, PLAN,
            new StartMigrationBatch.Request(analysis, runs, Optional.empty(),
                maxInFlight),
            COMMAND);
  }
}
