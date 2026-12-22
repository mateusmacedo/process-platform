package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.MockedDynamo.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.MigrationAnalysis;
import dev.processplatform.run.core.domain.model.MigrationAnalysisId;
import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationBatchId;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.Put;

class DynamoMigrationRequestsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final MigrationPlanId PLAN = new MigrationPlanId("plan-1");
  private static final RunId FIRST = new RunId("r-1");
  private static final RunId SECOND = new RunId("r-2");
  private static final CommandContext CONTEXT = new CommandContext(
      Actor.system(), new IdempotencyKey("k-1"), "hash-1", "corr-1");

  private final MockedDynamo dynamo = new MockedDynamo();

  private DynamoMigrationRequests requests() {
    return new DynamoMigrationRequests(dynamo.client, MockedDynamo.CONFIG,
        MockedDynamo.CLOCK);
  }

  @Test
  void startsAnAnalysisWithItsHeaderAndTheCommandInOneTransaction() {
    dynamo.acceptsWrites();
    MigrationAnalysis analysis = MigrationAnalysis.start(
        new MigrationAnalysisId("an-1"), PLAN, MockedDynamo.NOW);

    await(requests().startAnalysis(WORKSPACE, analysis, CONTEXT));

    List<Put> puts = dynamo.puts();
    assertEquals(2, puts.size());
    assertEquals("attribute_not_exists(pk)", puts.get(0).conditionExpression());
    assertEquals("run.analysis-requested.v1",
        puts.get(1).item().get("type").s());
    assertEquals("an-1", puts.get(1).item().get("aggregateId").s());
  }

  @Test
  void startsABatchWithItsHeaderItsRecordsAndTheFirstCommandsOnly() {
    dynamo.acceptsWrites();
    MigrationBatch batch = MigrationBatch.create(new MigrationBatchId("b-1"),
        PLAN, new MigrationAnalysisId("an-1"), List.of(FIRST, SECOND), 5, 1,
        Actor.system(), MockedDynamo.NOW);
    List<MigrationRecord> rows = batch.runs().stream()
        .map(run -> MigrationRecord.request(PLAN, Optional.of(batch.id()), run,
            new RunId(run.value() + "-nova"), false, Actor.system(),
            MockedDynamo.NOW))
        .toList();

    await(requests().startBatch(WORKSPACE, batch, rows, List.of(FIRST),
        CONTEXT));

    List<Put> puts = dynamo.puts();
    assertEquals(4, puts.size());
    assertEquals("run.migrate-requested.v1",
        puts.get(3).item().get("type").s());
    assertEquals("r-1", puts.get(3).item().get("aggregateId").s());
  }

  @Test
  void aRefusedTransactionIsAConflictForTheRequest() {
    dynamo.refusesWrites(MockedDynamo.canceled("ConditionalCheckFailed",
        "None"));
    MigrationAnalysis analysis = MigrationAnalysis.start(
        new MigrationAnalysisId("an-1"), PLAN, MockedDynamo.NOW);

    RunError failure = assertThrows(RunError.class,
        () -> await(requests().startAnalysis(WORKSPACE, analysis, CONTEXT)));

    assertEquals("conflict", failure.code().value());
  }

  @Test
  void aBatchMissingFromTheTableIsNotFound() {
    dynamo.readsNothing();

    assertEquals(Optional.empty(), await(new DynamoMigrationBatches(
        dynamo.client, MockedDynamo.CONFIG).find(WORKSPACE,
            new MigrationBatchId("b-1"))));
  }

  @Test
  void enqueuesTheNewItemsAndTheirCommandsWithoutRewritingTheBatch() {
    dynamo.acceptsWrites();
    MigrationRecord row = MigrationRecord.request(PLAN,
        Optional.of(new MigrationBatchId("b-1")), FIRST,
        new RunId("first-nova"), false, Actor.system(), MockedDynamo.NOW);

    await(requests().enqueueBatchItems(WORKSPACE, List.of(row), List.of(FIRST),
        CONTEXT));

    List<Put> puts = dynamo.puts();
    assertEquals(2, puts.size());
    assertEquals("attribute_not_exists(pk)", puts.get(0).conditionExpression());
    assertEquals("run.migrate-requested.v1",
        puts.get(1).item().get("type").s());
  }
}
