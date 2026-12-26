package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.run.persistence.MockedDynamo.NONE;
import static dev.processplatform.run.persistence.MockedDynamo.await;
import static dev.processplatform.run.persistence.RunSamples.STORED;
import static dev.processplatform.run.persistence.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunFact;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsResponse;

/** O tamanho de cada transação quando a gravação passa de 100 ações. */
class FittedWritesTest {

  private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");
  private static final String END = "evt-end";
  private static final int RUN_AND_RECEIPT = 2;
  private static final int PER_FACT = 2;

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoRuns runs = dynamo.runs();

  private static TransactWriteItem write(String name) {
    return TransactWriteItem.builder()
        .put(put -> put.tableName("t").item(Map.of("pk", RunTable.text(name))))
        .build();
  }

  private static List<TransactWriteItem> writes(String name, int count) {
    List<TransactWriteItem> writes = new ArrayList<>();
    for (int index = 0; index < count; index++) {
      writes.add(write(name + "-" + index));
    }
    return writes;
  }

  private static List<Integer> sizesOf(
      List<List<TransactWriteItem>> transactions) {
    return transactions.stream().map(List::size).toList();
  }

  private static List<Incident> incidents(Incident.State state, int count) {
    List<Incident> incidents = new ArrayList<>();
    for (int number = 1; number <= count; number++) {
      incidents.add(new Incident(new IncidentId("incident-" + number),
          new ActivationId("token-" + number), "approve", "Aprovar",
          Incident.Cause.TASK_EXPIRED, state, NOW, Optional.empty(),
          Optional.empty(), Optional.empty()));
    }
    return incidents;
  }

  private static ProcessRun withIncidents(Lifecycle lifecycle,
      Optional<Closing> closing, List<Incident> incidents) {
    ProcessRun base = RunSamples.activeRun();
    return new ProcessRun(base.id(), base.workspace(), base.card(),
        base.board(), base.process(), base.processName(), base.binding(),
        base.milestones(), base.trigger(), base.cardAssignee(),
        base.startedBy(), base.startedAt(), lifecycle, List.of(), incidents,
        Optional.empty(), Optional.empty(), closing, base.revision());
  }

  /** O encerramento, que fecha junto cada incidente da execução. */
  private static Change<ProcessRun> closingWith(int incidents) {
    ProcessRun closed = withIncidents(Lifecycle.CLOSED,
        Optional.of(new Closing(Closing.Cause.CANCELLED, Optional.empty(),
            Optional.empty(), NOW)),
        incidents(Incident.State.CLOSED, incidents));
    return Change.of(closed,
        new RunFact.RunClosed(RunSamples.occurrence("system", END), "c-1",
            "b-1", "cancelled", Optional.empty(), Optional.empty()));
  }

  private static CommandContext context() {
    return RunSamples.context(Actor.system(), END);
  }

  private static List<String> sortKeysOf(
      List<List<TransactWriteItem>> transactions, String prefix) {
    return transactions.stream().flatMap(List::stream)
        .map(action -> action.put().item().get("sk").s())
        .filter(key -> key.startsWith(prefix)).toList();
  }

  @Test
  void whatFitsGoesInOneTransactionInTheSameOrder() {
    List<TransactWriteItem> aggregate = writes("aggregate", 40);
    List<TransactWriteItem> records = writes("record", 60);
    List<TransactWriteItem> whole = new ArrayList<>(aggregate);
    whole.addAll(records);

    FittedWrites fitted = FittedWrites.of(aggregate, records);

    assertEquals(new FittedWrites(List.of(), whole, 40), fitted);
  }

  @Test
  void onlyTheExcessLeavesFirstAndTheRunStaysWithItsReceipt() {
    List<TransactWriteItem> aggregate = writes("aggregate", 251);
    List<TransactWriteItem> records = writes("record", 3);

    FittedWrites fitted = FittedWrites.of(aggregate, records);

    assertEquals(List.of(100, 54), sizesOf(fitted.before()));
    assertEquals(FittedWrites.MAX_ACTIONS, fitted.run().size());
    assertEquals(aggregate.getFirst(), fitted.run().getFirst());
    assertEquals(records.getFirst(), fitted.run().get(fitted.receipt()));
    List<TransactWriteItem> derived = new ArrayList<>();
    fitted.before().forEach(derived::addAll);
    derived.addAll(fitted.run().subList(1, fitted.receipt()));
    assertEquals(aggregate.subList(1, aggregate.size()), derived);
  }

  @Test
  void theRecordsThatDoNotFitAloneStayWholeForTheTableToRefuse() {
    List<TransactWriteItem> aggregate = writes("aggregate", 5);
    List<TransactWriteItem> records = writes("record", 120);

    FittedWrites fitted = FittedWrites.of(aggregate, records);

    assertEquals(List.of(), fitted.before());
    assertEquals(125, fitted.run().size());
    assertEquals(5, fitted.receipt());
  }

  @Test
  void theEndOfARunWithAHundredIncidentsClosesTheExcessBeforeTheRun() {
    dynamo.acceptsWrites();

    ProcessRun saved = await(
        runs.save(WORKSPACE, closingWith(100), context()));

    List<List<TransactWriteItem>> transactions = dynamo.transactions();
    assertEquals(Lifecycle.CLOSED, saved.lifecycle());
    assertEquals(List.of(4, 100), sizesOf(transactions));
    List<String> incidents = sortKeysOf(transactions,
        RunTable.INCIDENT_PREFIX);
    assertEquals(100, incidents.size());
    assertEquals(100, Set.copyOf(incidents).size());
    assertEquals(4,
        sortKeysOf(transactions.subList(0, 1), RunTable.INCIDENT_PREFIX)
            .size());
    assertFalse(transactions.getFirst().getFirst().put().item()
        .containsKey("gsi4pk"));
  }

  @Test
  void aBatchOfThirtyIncidentsFitsInOneTransaction() {
    dynamo.acceptsWrites();
    ProcessRun run = withIncidents(Lifecycle.ACTIVE, Optional.empty(),
        incidents(Incident.State.OPEN, 100));
    List<RunFact> opened = new ArrayList<>();
    for (int number = 1; number <= 30; number++) {
      opened.add(new RunFact.IncidentOpened(
          RunSamples.occurrence("system", END), "incident-" + number,
          "token-" + number, "approve", "Aprovar", "task-expired",
          Optional.empty()));
    }

    await(runs.save(WORKSPACE, new Change<>(run, opened), context()));

    assertEquals(
        List.of(RUN_AND_RECEIPT + opened.size() + PER_FACT * opened.size()),
        sizesOf(dynamo.transactions()));
  }

  @Test
  void aConflictBeforeTheRunIsTheDisputeTheUseCaseTriesAgain() {
    dynamo.refusesWrites(MockedDynamo.canceled("TransactionConflict"));

    RunError refused = assertThrows(RunError.class,
        () -> await(runs.save(WORKSPACE, closingWith(100), context())));

    assertEquals(RunError.Code.CONFLICT, refused.code());
    assertEquals(1, dynamo.transactions().size());
  }

  @Test
  void theRepeatedEndIsRecognizedByTheReceiptAfterTheExcess() {
    Change<ProcessRun> closing = closingWith(100);
    dynamo.reads(ReceiptItem.of(WORKSPACE, RunSamples.RUN, context(),
        Outcome.CHANGED, RunItem.of(WORKSPACE, closing.state(), STORED),
        NOW.plus(CommandRecords.RECEIPT_LIFETIME)));
    List<String> reasons = new ArrayList<>(Collections.nCopies(97, NONE));
    reasons.add(CONDITION_FAILED);
    when(dynamo.client
        .transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            TransactWriteItemsResponse.builder().build()))
        .thenReturn(CompletableFuture.failedFuture(
            MockedDynamo.canceled(reasons.toArray(String[]::new))));

    ProcessRun answered = await(
        runs.save(WORKSPACE, closing, context()));

    assertEquals(STORED, answered.revision());
    assertEquals(100, answered.incidents().size());
  }
}
