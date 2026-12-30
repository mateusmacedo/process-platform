package dev.processplatform.run.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.MigrationAnalysisId;
import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationBatchId;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.MigrationStage;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.ProcessGraphs;
import io.smallrye.mutiny.Uni;

class MigrationIdempotencyUseCasesTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final MigrationPlanId PLAN = new MigrationPlanId("plan-1");
  private static final MigrationPlanId OTHER_PLAN = new MigrationPlanId(
      "plan-2");
  private static final MigrationBatchId BATCH = new MigrationBatchId("b-1");
  private static final ProcessRef FROM = new ProcessRef("p-buy", 1);
  private static final ProcessRef TO = new ProcessRef("p-buy", 2);
  private static final Instant AT = Instant.parse("2026-12-19T12:00:00Z");
  private static final Clock CLOCK = Clock.fixed(AT, ZoneOffset.UTC);
  private static final List<RunId> RUNS = List.of(new RunId("r-1"),
      new RunId("r-2"));

  private final FakeGrants grants = new FakeGrants().allow(WORKSPACE,
      RunPermission.MIGRATE);
  private final InMemoryMigrationReceipts receipts = new InMemoryMigrationReceipts();
  private final InMemoryMigrationPlans plans = new InMemoryMigrationPlans(
      receipts);
  private final InMemoryProcessGraphs graphs = new InMemoryProcessGraphs();
  private final HeldBatches batches = new HeldBatches(receipts);
  private final BreakableRecords records = new BreakableRecords();
  private final AtomicInteger replays = new AtomicInteger();

  @BeforeEach
  void storeTheVersions() {
    graphs.put(FROM, graph());
    graphs.put(TO, graph());
  }

  @Test
  void answersTheFirstPlanToARepeatedCreation() {
    MigrationPlan first = await(create(graphs, PLAN, key("k-1", "hash")));

    MigrationPlan again = await(
        create(graphs, OTHER_PLAN, key("k-1", "hash")));

    assertEquals(first.id(), again.id());
    assertTrue(await(plans.find(WORKSPACE, OTHER_PLAN)).isEmpty());
    assertEquals(1, replays.get());
  }

  @Test
  void refusesTheKeyOfACreationForAnotherPlan() {
    await(create(graphs, PLAN, key("k-1", "hash")));

    RunError error = assertRefused(
        create(graphs, OTHER_PLAN, key("k-1", "other")));

    assertEquals("idempotency_key_reused", error.code().value());
    assertTrue(await(plans.find(WORKSPACE, OTHER_PLAN)).isEmpty());
  }

  @Test
  void createsOnePlanWhenTwoRequestsWithTheSameKeyRunTogether() {
    CompletableFuture<Void> gate = new CompletableFuture<>();
    ProcessGraphs held = held(gate);
    CompletableFuture<MigrationPlan> first = create(held, PLAN,
        key("k-1", "hash")).subscribeAsCompletionStage();
    CompletableFuture<MigrationPlan> second = create(held, OTHER_PLAN,
        key("k-1", "hash")).subscribeAsCompletionStage();

    gate.complete(null);

    assertEquals(first.join().id(), second.join().id());
    assertEquals(1, storedPlans());
    assertEquals(1, replays.get());
  }

  @Test
  void answersTheFirstMapReplacementToARepetition() {
    await(create(graphs, PLAN, key("k-plan", "hash-plan")));
    await(replace(graphs, key("k-1", "hash")));

    MigrationPlan again = await(replace(graphs, key("k-1", "hash")));

    assertEquals(Revision.unsaved().next(), again.revision());
    assertEquals(Revision.unsaved().next(), storedRevision());
    assertEquals(1, replays.get());
  }

  @Test
  void refusesTheKeyOfAReplacementForAnotherMap() {
    await(create(graphs, PLAN, key("k-plan", "hash-plan")));
    await(replace(graphs, key("k-1", "hash")));

    RunError error = assertRefused(replace(graphs, key("k-1", "other")));

    assertEquals("idempotency_key_reused", error.code().value());
    assertEquals(Revision.unsaved().next(), storedRevision());
  }

  @Test
  void replacesTheMapOnceWhenTwoRequestsWithTheSameKeyRunTogether() {
    await(create(graphs, PLAN, key("k-plan", "hash-plan")));
    CompletableFuture<Void> gate = new CompletableFuture<>();
    ProcessGraphs held = held(gate);
    CompletableFuture<MigrationPlan> first = replace(held,
        key("k-1", "hash")).subscribeAsCompletionStage();
    CompletableFuture<MigrationPlan> second = replace(held,
        key("k-1", "hash")).subscribeAsCompletionStage();

    gate.complete(null);

    assertEquals(first.join().revision(), second.join().revision());
    assertEquals(Revision.unsaved().next(), storedRevision());
    assertEquals(1, replays.get());
  }

  @Test
  void answersTheSameViewToARepeatedCancellation() {
    openBatch();
    MigrationBatchView first = await(cancel(key("k-1", "hash")));
    int writes = records.writes.get();

    MigrationBatchView again = await(cancel(key("k-1", "hash")));

    assertEquals(first, again);
    assertEquals(writes, records.writes.get());
    assertEquals(1, replays.get());
  }

  @Test
  void refusesTheKeyOfACancellationForAnotherBatch() {
    openBatch();
    await(cancel(key("k-1", "hash")));

    RunError error = assertRefused(cancel(key("k-1", "other")));

    assertEquals("idempotency_key_reused", error.code().value());
  }

  @Test
  void abortsEachItemOnceWhenTwoCancellationsRunTogether() {
    openBatch();
    int writes = records.writes.get();
    CompletableFuture<Void> gate = new CompletableFuture<>();
    batches.gate = gate;
    CompletableFuture<MigrationBatchView> first = cancel(key("k-1", "hash"))
        .subscribeAsCompletionStage();
    CompletableFuture<MigrationBatchView> second = cancel(key("k-1", "hash"))
        .subscribeAsCompletionStage();

    gate.complete(null);

    assertEquals(first.join(), second.join());
    assertEquals(writes + RUNS.size(), records.writes.get());
    assertEquals(1, replays.get());
  }

  @Test
  void finishesAnInterruptedCancellationOnTheRepetition() {
    openBatch();
    records.broken.set(true);
    var interrupted = cancel(key("k-1", "hash"));
    assertThrows(IllegalStateException.class, () -> await(interrupted));
    records.broken.set(false);

    MigrationBatchView view = await(cancel(key("k-1", "hash")));

    assertEquals(RUNS.size(), view.report().cancelled());
    assertEquals(MigrationStage.ABORTED, stageOf(RUNS.get(1)));
  }

  @Test
  void doesNotCountAsAReplayTheFirstRequestThatRecoversByItself() {
    openBatch();
    records.failOnce.set(true);

    await(cancel(key("k-1", "hash")));

    assertEquals(0, replays.get());
  }

  private static Graph graph() {
    return Graph.of(List.of(Node.of("t1", NodeKind.TASK, "Tarefa")), List.of());
  }

  private static <T> T await(Uni<T> uni) {
    return uni.await().indefinitely();
  }

  private static RunError assertRefused(Uni<?> uni) {
    return assertThrows(RunError.class, () -> await(uni));
  }

  private MigrationKey key(String key, String requestHash) {
    return new MigrationKey(new IdempotencyKey(key), requestHash,
        replays::incrementAndGet);
  }

  private ProcessGraphs held(CompletableFuture<Void> gate) {
    return (workspace, version) -> Uni.createFrom().completionStage(gate)
        .flatMap(ignored -> graphs.find(workspace, version));
  }

  private Uni<MigrationPlan> create(ProcessGraphs versions,
      MigrationPlanId id, MigrationKey key) {
    return new CreateMigrationPlan(grants, plans, versions, receipts, CLOCK)
        .execute(WORKSPACE, id, FROM, TO, Optional.empty(), key);
  }

  private Uni<MigrationPlan> replace(ProcessGraphs versions, MigrationKey key) {
    return new UpdateMigrationPlan(grants, plans, versions, receipts, CLOCK)
        .execute(WORKSPACE, PLAN, Revision.unsaved(), Map.of("t1", "t1"), key);
  }

  private Uni<MigrationBatchView> cancel(MigrationKey key) {
    return new CancelMigrationBatch(grants, batches, records, receipts, CLOCK)
        .execute(WORKSPACE, BATCH, key);
  }

  private long storedPlans() {
    return List.of(PLAN, OTHER_PLAN).stream()
        .filter(id -> await(plans.find(WORKSPACE, id)).isPresent()).count();
  }

  private Revision storedRevision() {
    return await(plans.find(WORKSPACE, PLAN)).orElseThrow().revision();
  }

  private void openBatch() {
    await(batches.save(WORKSPACE, MigrationBatch.create(BATCH, PLAN,
        new MigrationAnalysisId("an-1"), RUNS, 75, 2, Actor.system(), AT)));
    for (RunId run : RUNS) {
      await(records.save(WORKSPACE, new MigrationRecord(PLAN,
          Optional.of(BATCH), run, new RunId(run.value() + "-n"),
          MigrationStage.REQUESTED, Optional.empty(), false, Actor.system(),
          Optional.empty(), Revision.unsaved(), AT, AT)));
    }
  }

  private MigrationStage stageOf(RunId run) {
    return await(records.find(WORKSPACE, PLAN, run)).orElseThrow().stage();
  }

  private static final class HeldBatches extends InMemoryMigrationBatches {

    private CompletableFuture<Void> gate = CompletableFuture
        .completedFuture(null);

    private HeldBatches(InMemoryMigrationReceipts receipts) {
      super(receipts);
    }

    @Override
    public Uni<Optional<MigrationBatch>> find(WorkspaceId workspace,
        MigrationBatchId id) {
      return Uni.createFrom().completionStage(gate)
          .flatMap(ignored -> super.find(workspace, id));
    }
  }

  private static final class BreakableRecords extends InMemoryMigrationRecords {

    private final AtomicBoolean broken = new AtomicBoolean();
    private final AtomicBoolean failOnce = new AtomicBoolean();
    private final AtomicInteger writes = new AtomicInteger();

    @Override
    public Uni<MigrationRecord> save(WorkspaceId workspace,
        MigrationRecord migrationRecord) {
      boolean second = migrationRecord.run().equals(RUNS.get(1))
          && migrationRecord.stage() == MigrationStage.ABORTED;
      if (second && (broken.get() || failOnce.getAndSet(false))) {
        return Uni.createFrom()
            .failure(new IllegalStateException("records down"));
      }
      writes.incrementAndGet();
      return super.save(workspace, migrationRecord);
    }
  }
}
