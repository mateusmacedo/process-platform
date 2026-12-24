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
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.InterpreterEffect.SignalSubscriptions;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.SignalSubscription;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/** As inscrições de sinal: o item, a gravação por diferença e a leitura. */
class SignalSubscriptionsPersistenceTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final SignalSubscription NAMED = new SignalSubscription(
      "esperar", "token-1", "parada");
  private static final SignalSubscription ANY = new SignalSubscription(
      "borda", "token-2", null);

  private final MockedDynamo dynamo = new MockedDynamo();

  private static Authorship bySystem(String cause) {
    return new Authorship(WORKSPACE, Actor.system(), new IdempotencyKey(cause),
        MockedDynamo.NOW);
  }

  private static ProcessRun listening(SignalSubscription... subscriptions) {
    return RunSamples.activeRun()
        .project(new SignalSubscriptions(List.of(subscriptions)),
            bySystem("evt-1"))
        .state();
  }

  private static String key(TransactWriteItem write) {
    Map<String, AttributeValue> found = write.put() == null
        ? write.delete().key()
        : write.put().item();
    return found.get("pk").s() + " " + found.get("sk").s();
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
  void deletesTheSubscriptionTheRunReleased() {
    ProcessRun read = RunItem.toRun(
        RunItem.of(WORKSPACE, listening(NAMED), RunSamples.STORED));

    List<TransactWriteItem> writes = SignalSubscriptionItems.writes(
        CONFIG.value(), WORKSPACE,
        read.project(new SignalSubscriptions(List.of()),
            bySystem("evt-2")).state());

    assertEquals(1, writes.size());
    assertEquals("WS#w-1#SUB#signal#parada r-1#token-1", key(writes.get(0)));
    assertEquals("run-test", writes.get(0).delete().tableName());
  }

  @Test
  void keepsTheListeningOnTheRunItem() {
    ProcessRun read = RunItem.toRun(
        RunItem.of(WORKSPACE, listening(NAMED, ANY), RunSamples.STORED));

    assertEquals(List.of(NAMED, ANY), read.listening().current());
    assertFalse(read.listening().changed());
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
