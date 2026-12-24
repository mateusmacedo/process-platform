package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.MockedDynamo.CONFIG;
import static dev.processplatform.run.persistence.MockedDynamo.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.InterpreterEffect.SignalListeners;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.SignalListener;
import dev.processplatform.run.core.domain.model.SignalSubscription;
import dev.processplatform.run.core.domain.model.TaskForm;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/** As inscrições de sinal: o item, a gravação por diferença e a leitura. */
class SignalSubscriptionsPersistenceTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final SignalListener NAMED = new SignalListener(
      new SignalSubscription("esperar", "token-1", "parada"),
      "Esperar a parada", Optional.empty());
  private static final SignalListener NAMED_BY_BOUNDARY = new SignalListener(
      NAMED.subscription(), "Esperar a parada",
      Optional.of(new TaskForm.ExceptionOption("borda", "Parada", false)));
  private static final SignalListener ANY = new SignalListener(
      new SignalSubscription("cobrar", "token-2", null), "Cobrar",
      Optional.of(new TaskForm.ExceptionOption("aviso", "Aviso", true)));

  private final MockedDynamo dynamo = new MockedDynamo();

  private static Authorship bySystem(String cause) {
    return new Authorship(WORKSPACE, Actor.system(), new IdempotencyKey(cause),
        MockedDynamo.NOW);
  }

  private static Change<ProcessRun> listeningChange(
      SignalListener... listeners) {
    return RunSamples.activeRun().project(
        new SignalListeners(List.of(listeners)), bySystem("evt-1"));
  }

  private static ProcessRun listening(SignalListener... listeners) {
    return listeningChange(listeners).state();
  }

  private static String key(TransactWriteItem write) {
    return keyOf(write.put() == null
        ? write.delete().key()
        : write.put().item());
  }

  private static String keyOf(Map<String, AttributeValue> item) {
    return item.get("pk").s() + " " + item.get("sk").s();
  }

  @Test
  void writesOneItemPerNewSubscription() {
    List<TransactWriteItem> writes = SignalSubscriptionItems
        .writes(CONFIG.value(), WORKSPACE, listening(NAMED, ANY));

    assertEquals(List.of("WS#w-1#SUB#signal#parada r-1#token-1",
        "WS#w-1#SUB#any-signal r-1#token-2"),
        writes.stream().map(SignalSubscriptionsPersistenceTest::key)
            .toList());
    assertEquals("r-1", writes.get(0).put().item().get("runId").s());
  }

  @Test
  void writesOneItemForTheWaitAndTheBoundaryOfTheSameSignal() {
    List<TransactWriteItem> writes = SignalSubscriptionItems
        .writes(CONFIG.value(), WORKSPACE,
            listening(NAMED, NAMED_BY_BOUNDARY));

    assertEquals(List.of("WS#w-1#SUB#signal#parada r-1#token-1"),
        writes.stream().map(SignalSubscriptionsPersistenceTest::key)
            .toList());
  }

  @Test
  void savesTheListeningWithoutFactsInTheTransactionOfTheRun() {
    dynamo.acceptsWrites();

    ProcessRun saved = await(dynamo.runs().save(WORKSPACE,
        listeningChange(NAMED, ANY),
        RunSamples.context(Actor.system(), "evt-1")));

    List<Map<String, AttributeValue>> written = dynamo.puts().stream()
        .map(Put::item).toList();
    assertEquals(
        List.of("WS#w-1#RUN#r-1 RUN", "WS#w-1#SUB#signal#parada r-1#token-1",
            "WS#w-1#SUB#any-signal r-1#token-2",
            "WS#w-1#IDEMPOTENCY#system#evt-1 RUN#r-1"),
        written.stream().map(SignalSubscriptionsPersistenceTest::keyOf)
            .toList());
    assertEquals(List.of(NAMED, ANY),
        RunItem.toRun(written.get(0)).listening().current());
    assertEquals(RunSamples.STORED, saved.revision());
    assertEquals(List.of(NAMED, ANY), saved.listening().current());
    assertFalse(saved.listening().changed());
  }

  @Test
  void deletesTheSubscriptionTheRunReleased() {
    ProcessRun read = RunItem.toRun(
        RunItem.of(WORKSPACE, listening(NAMED), RunSamples.STORED));

    List<TransactWriteItem> writes = SignalSubscriptionItems.writes(
        CONFIG.value(), WORKSPACE,
        read.project(new SignalListeners(List.of()),
            bySystem("evt-2")).state());

    assertEquals(1, writes.size());
    assertEquals("WS#w-1#SUB#signal#parada r-1#token-1", key(writes.get(0)));
    assertEquals("run-test", writes.get(0).delete().tableName());
  }

  @Test
  void keepsTheListeningOnTheRunItem() {
    ProcessRun read = RunItem.toRun(
        RunItem.of(WORKSPACE, listening(NAMED, NAMED_BY_BOUNDARY, ANY),
            RunSamples.STORED));

    assertEquals(List.of(NAMED, NAMED_BY_BOUNDARY, ANY),
        read.listening().current());
    assertFalse(read.listening().changed());
  }

  @Test
  void theRunStoredWithoutListeningListensToNothing() {
    Map<String, AttributeValue> item = RunItem.of(WORKSPACE,
        RunSamples.activeRun(), RunSamples.STORED);

    assertFalse(item.containsKey("signals"));
    assertEquals(List.of(), RunItem.toRun(item).listening().current());
  }

  @Test
  void readsEveryPageOfTheNameAndOfAnySignalOnce() {
    Map<String, AttributeValue> last = Map.of("pk", RunTable.text("p"), "sk",
        RunTable.text("s"));
    when(dynamo.client.query(any(QueryRequest.class)))
        .thenReturn(page(last, "r-1"), page(null, "r-2"),
            page(null, "r-1", "r-3"));

    List<RunId> found = await(
        new DynamoSignalSubscribers(dynamo.client, CONFIG)
            .hearing(WORKSPACE, "parada"));

    assertEquals(
        List.of(new RunId("r-1"), new RunId("r-2"), new RunId("r-3")), found);
    ArgumentCaptor<QueryRequest> sent = ArgumentCaptor
        .forClass(QueryRequest.class);
    verify(dynamo.client, times(3)).query(sent.capture());
    assertEquals(
        List.of("WS#w-1#SUB#signal#parada", "WS#w-1#SUB#signal#parada",
            "WS#w-1#SUB#any-signal"),
        sent.getAllValues().stream()
            .map(query -> query.expressionAttributeValues().get(":pk").s())
            .toList());
  }

  private static CompletableFuture<QueryResponse> page(
      Map<String, AttributeValue> lastKey, String... runs) {
    QueryResponse.Builder response = QueryResponse.builder()
        .items(java.util.Arrays.stream(runs)
            .map(run -> Map.of("runId", RunTable.text(run)))
            .toList());
    if (lastKey != null) {
      response.lastEvaluatedKey(lastKey);
    }
    return CompletableFuture.completedFuture(response.build());
  }
}
