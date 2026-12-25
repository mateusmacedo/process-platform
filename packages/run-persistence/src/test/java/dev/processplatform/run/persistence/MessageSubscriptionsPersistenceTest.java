package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.MockedDynamo.CONFIG;
import static dev.processplatform.run.persistence.MockedDynamo.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.process.graph.domain.model.MessageCorrelation.Candidate;
import dev.processplatform.run.core.domain.model.Activation;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MessageListeners;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MessageWaitStarted;
import dev.processplatform.run.core.domain.model.MessageListener;
import dev.processplatform.run.core.domain.model.MessageSubscription;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.TaskForm;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/** As esperas de mensagem: o item, a gravação por diferença e a leitura. */
class MessageSubscriptionsPersistenceTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final Instant DUE = Instant.parse("2026-12-11T12:00:00Z");
  private static final MessageListener STEP = new MessageListener(
      new MessageSubscription("esperar", "token-3", "pagamento"),
      "Esperar o pagamento", Optional.empty());
  private static final MessageListener BOUNDARY = new MessageListener(
      new MessageSubscription("approve", "token-1", "cancelamento"),
      "Aprovar", Optional.of(
          new TaskForm.ExceptionOption("borda", "Cancelado", true)));

  private final MockedDynamo dynamo = new MockedDynamo();

  private static Authorship bySystem(String cause) {
    return new Authorship(WORKSPACE, Actor.system(), new IdempotencyKey(cause),
        MockedDynamo.NOW);
  }

  private static Change<ProcessRun> listeningChange(
      MessageListener... listeners) {
    return RunSamples.activeRun().project(
        new MessageListeners(List.of(listeners)), bySystem("evt-1"));
  }

  private static String keyOf(Map<String, AttributeValue> item) {
    return item.get("pk").s() + " " + item.get("sk").s();
  }

  private static ProcessRun stored(ProcessRun run) {
    return RunItem.toRun(RunItem.of(WORKSPACE, run, RunSamples.STORED));
  }

  @Test
  void savesTheWaitsWithoutFactsInTheTransactionOfTheRun() {
    dynamo.acceptsWrites();

    ProcessRun saved = await(dynamo.runs().save(WORKSPACE,
        listeningChange(STEP, BOUNDARY),
        RunSamples.context(Actor.system(), "evt-1")));

    List<Map<String, AttributeValue>> written = dynamo.puts().stream()
        .map(Put::item).toList();
    assertEquals(List.of("WS#w-1#RUN#r-1 RUN",
        "WS#w-1#SUB#message#pagamento r-1#token-3",
        "WS#w-1#SUB#message#cancelamento r-1#token-1",
        "WS#w-1#IDEMPOTENCY#system#evt-1 RUN#r-1"),
        written.stream()
            .map(MessageSubscriptionsPersistenceTest::keyOf).toList());
    assertEquals("r-1", written.get(1).get("runId").s());
    assertEquals("token-3", written.get(1).get("activationId").s());
    assertEquals(List.of(STEP, BOUNDARY), saved.messages().current());
    assertFalse(saved.messages().changed());
  }

  @Test
  void deletesTheWaitTheRunReleased() {
    ProcessRun read = stored(listeningChange(STEP, BOUNDARY).state());

    List<TransactWriteItem> writes = MessageSubscriptionItems.writes(
        CONFIG.value(), WORKSPACE,
        read.project(new MessageListeners(List.of(BOUNDARY)),
            bySystem("evt-2")).state());

    assertEquals(1, writes.size());
    assertEquals("WS#w-1#SUB#message#pagamento r-1#token-3",
        keyOf(writes.get(0).delete().key()));
    assertEquals("run-test", writes.get(0).delete().tableName());
  }

  @Test
  void keepsWhoWaitsAndTheLastRequestOnTheRunItem() {
    ProcessRun requested = listeningChange(STEP, BOUNDARY).state()
        .requestMessage(new ActivationId("token-3"), "pagamento",
            Map.of("valor", 10), bySystem("k-1"))
        .state();

    ProcessRun read = stored(requested);

    assertEquals(requested.messages().current(), read.messages().current());
    assertEquals(MockedDynamo.NOW, read.messageReceipt(
        new ActivationId("token-3"), "pagamento").receivedAt());
    assertFalse(read.messages().changed());
  }

  @Test
  void theRunStoredWithoutWaitsAwaitsNoMessage() {
    Map<String, AttributeValue> item = RunItem.of(WORKSPACE,
        RunSamples.activeRun(), RunSamples.STORED);

    assertFalse(item.containsKey("messages"));
    assertEquals(List.of(), RunItem.toRun(item).messages().current());
  }

  @Test
  void keepsTheStepThatWaitsForTheMessageAndItsDueDate() {
    ProcessRun waiting = RunSamples.activeRun().project(
        new MessageWaitStarted(new ActivationId("token-3"), "esperar",
            "Esperar o pagamento", List.of("pagamento"), Optional.of(DUE)),
        bySystem("evt-1")).state();

    Activation read = stored(waiting).activation(new ActivationId("token-3"))
        .orElseThrow();

    assertEquals(Activation.Waiting.MESSAGE, read.waiting());
    assertEquals(Optional.of(DUE), read.dueAt());
  }

  @Test
  void readsEveryPageOfTheWaitsOfTheName() {
    Map<String, AttributeValue> last = Map.of("pk", RunTable.text("p"), "sk",
        RunTable.text("s"));
    when(dynamo.client.query(any(QueryRequest.class)))
        .thenReturn(page(last, "r-1"), page(Map.of(), "r-1", "r-2"));

    List<Candidate<MessageTarget>> found = await(
        new DynamoMessageWaits(dynamo.client, CONFIG)
            .awaiting(WORKSPACE, "pagamento"));

    assertEquals(List.of("r-1", "r-1", "r-2"),
        found.stream().map(wait -> wait.target().run().value()).toList());
    assertEquals(new Candidate<>(new MessageTarget(new RunId("r-1"),
        new ActivationId("token-of-r-1")), List.of()), found.get(0));
    ArgumentCaptor<QueryRequest> sent = ArgumentCaptor
        .forClass(QueryRequest.class);
    verify(dynamo.client, times(2)).query(sent.capture());
    assertEquals("WS#w-1#SUB#message#pagamento",
        sent.getValue().expressionAttributeValues().get(":pk").s());
    assertEquals(last, sent.getValue().exclusiveStartKey());
  }

  private static CompletableFuture<QueryResponse> page(
      Map<String, AttributeValue> lastKey, String... runs) {
    List<Map<String, AttributeValue>> items = Stream.of(runs)
        .map(run -> Map.of("runId", RunTable.text(run), "activationId",
            RunTable.text("token-of-" + run)))
        .toList();
    return CompletableFuture.completedFuture(QueryResponse.builder()
        .items(items).lastEvaluatedKey(lastKey).build());
  }
}
