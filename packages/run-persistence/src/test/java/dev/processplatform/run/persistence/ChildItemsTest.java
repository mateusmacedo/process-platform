package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.MockedDynamo.CONFIG;
import static dev.processplatform.run.persistence.MockedDynamo.await;
import static dev.processplatform.run.persistence.RunSamples.STORED;
import static dev.processplatform.run.persistence.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.Activation;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.ParentRun;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.port.out.Runs;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

/**
 * A execução filha na tabela (ADR 0043): a mãe no item da filha, a espera da
 * filha na ativação da mãe, o item da filha na partição da mãe e a página
 * das filhas.
 */
class ChildItemsTest {

  private static final RunId MOTHER = new RunId("r-0");
  private static final ParentRun PARENT = new ParentRun(MOTHER,
      new ActivationId("token-3"));

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoRuns runs = dynamo.runs();

  private static ProcessRun child() {
    ProcessRun base = RunSamples.activeRun();
    return new ProcessRun(base.id(), base.workspace(), base.card(),
        base.board(), base.process(), base.processName(), base.binding(),
        List.of(), base.trigger(), base.cardAssignee(), base.startedBy(),
        base.startedAt(), base.lifecycle(), List.of(), List.of(),
        Optional.empty(), Optional.empty(), Optional.empty(),
        base.revision(), Optional.of(PARENT));
  }

  private static ProcessRun waitingChild() {
    ProcessRun base = RunSamples.activeRun();
    Activation waiting = new Activation(new ActivationId("token-1"), "sp",
        "Pagar", Activation.Waiting.CHILD, Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.of(new RunId("r-1.token-1")));
    return new ProcessRun(base.id(), base.workspace(), base.card(),
        base.board(), base.process(), base.processName(), base.binding(),
        base.milestones(), base.trigger(), base.cardAssignee(),
        base.startedBy(), base.startedAt(), base.lifecycle(),
        List.of(waiting), List.of(), Optional.empty(), Optional.empty(),
        Optional.empty(), base.revision());
  }

  private static RunFact paused() {
    return new RunFact.RunPaused(RunSamples.occurrence("system", "evt-p"));
  }

  private static String cursorOf(String partition, String sort) {
    return Base64.getUrlEncoder().withoutPadding()
        .encodeToString((partition + "\n" + sort).getBytes());
  }

  @Test
  void keepsTheMotherOfTheChildInTheItemAndLeavesItOutOfTheRoot() {
    Map<String, AttributeValue> item = RunItem.of(WORKSPACE, child(), STORED);

    assertEquals("r-0", item.get("parentRunId").s());
    assertEquals("token-3", item.get("parentActivationId").s());
    assertEquals(Optional.of(PARENT), RunItem.toRun(item).parent());
    assertFalse(RunItem.of(WORKSPACE, RunSamples.activeRun(), STORED)
        .containsKey("parentRunId"));
  }

  @Test
  void keepsTheChildThatTheActivationWaitsFor() {
    ProcessRun mother = waitingChild();

    Map<String, AttributeValue> item = RunItem.of(WORKSPACE, mother, STORED);

    assertEquals(mother.activations(), RunItem.toRun(item).activations());
    assertTrue(item.get("activations").s().contains("\"childRunId\""));
  }

  @Test
  void savingTheChildWritesItsItemInThePartitionOfTheMother() {
    dynamo.acceptsWrites();

    await(runs.save(WORKSPACE, Change.of(child(), paused()),
        RunSamples.context(Actor.system(), "evt-p")));

    Put mirror = dynamo.puts().get(1);
    Map<String, AttributeValue> item = mirror.item();
    assertEquals("WS#w-1#RUN#r-0", item.get("pk").s());
    assertEquals(ChildItems.sortKey(child()), item.get("sk").s());
    assertTrue(item.get("sk").s().startsWith("CHILD#"));
    assertFalse(item.containsKey("gsi1pk"));
    assertFalse(item.containsKey("gsi2sk"));
    assertEquals("r-1", item.get("runId").s());
    assertNull(mirror.conditionExpression());
  }

  @Test
  void creatingTheChildWritesItsItemAndARootRunWritesNone() {
    dynamo.acceptsWrites();

    await(runs.create(WORKSPACE, Change.of(child(), paused()),
        RunSamples.context(Actor.system(), "evt-c")));

    assertEquals("WS#w-1#RUN#r-0", dynamo.puts().get(1).item().get("pk").s());
    assertEquals(List.of(), ChildItems.writes("t", WORKSPACE,
        RunSamples.activeRun(), Map.of()));
  }

  @Test
  void listsTheChildrenFromThePartitionOfTheMotherWithAStrongRead() {
    Map<String, AttributeValue> item = new HashMap<>(
        RunItem.of(WORKSPACE, child(), STORED));
    item.put("pk", AttributeValue.fromS("WS#w-1#RUN#r-0"));
    item.put("sk", AttributeValue.fromS(ChildItems.sortKey(child())));
    when(dynamo.client.query(any(QueryRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(QueryResponse.builder()
            .items(List.of(item))
            .lastEvaluatedKey(Map.of("pk", item.get("pk"), "sk",
                item.get("sk")))
            .build()));

    Runs.Results page = await(runs.children(WORKSPACE, MOTHER,
        cursorOf("WS#w-1#RUN#r-0", "CHILD#a#b"), 20));

    ArgumentCaptor<QueryRequest> sent = ArgumentCaptor
        .forClass(QueryRequest.class);
    verify(dynamo.client).query(sent.capture());
    QueryRequest query = sent.getValue();
    assertNull(query.indexName());
    assertTrue(query.consistentRead());
    assertEquals("pk = :partition AND begins_with(sk, :prefix)",
        query.keyConditionExpression());
    assertEquals("CHILD#",
        query.expressionAttributeValues().get(":prefix").s());
    assertEquals("CHILD#a#b", query.exclusiveStartKey().get("sk").s());
    assertEquals(20, query.limit());
    assertEquals(List.of(new RunId("r-1")),
        page.runs().stream().map(ProcessRun::id).toList());
    assertNotNull(page.nextCursor());
  }

  @Test
  void theLastPageOfChildrenHasNoCursor() {
    when(dynamo.client.query(any(QueryRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            QueryResponse.builder().items(List.of()).build()));

    Runs.Results page = await(runs.children(WORKSPACE, MOTHER, null, 20));

    assertEquals(List.of(), page.runs());
    assertNull(page.nextCursor());
  }

  @Test
  void refusesTheCursorOfAnotherMotherOrThatIsNotOfAChild() {
    ChildListing reading = new ChildListing("WS#w-1#RUN#r-0");

    String table = CONFIG.value();
    String ofAnotherMother = cursorOf("WS#w-1#RUN#r-9", "CHILD#a");
    assertEquals(RunError.Code.INVALID_INPUT,
        assertThrows(RunError.class,
            () -> reading.query(table, 20, ofAnotherMother)).code());
    String notOfAChild = cursorOf("WS#w-1#RUN#r-0", "TIMELINE#1");
    assertThrows(RunError.class, () -> reading.query(table, 20, notOfAChild));
    assertThrows(RunError.class, () -> reading.query(table, 20, "%%%"));
    String oneKeyOnly = Base64.getUrlEncoder()
        .encodeToString("só uma".getBytes());
    assertThrows(RunError.class, () -> reading.query(table, 20, oneKeyOnly));
    assertNull(reading.cursorAfter(Map.of()));
  }

  @Test
  void writesTheBodiesOfTheFactsOfTheChild() {
    assertEquals("{\"runId\":\"r-1\",\"activationId\":\"token-1\","
        + "\"step\":\"sp\",\"stepName\":\"Pagar\",\"childRunId\":"
        + "\"r-1.token-1\",\"processId\":\"p-pay\",\"processVersion\":3}",
        EventBodies.of(new RunFact.ChildStarted(
            RunSamples.occurrence("system", "e"), "token-1", "sp", "Pagar",
            "r-1.token-1", "p-pay", 3)));
    assertEquals("{\"runId\":\"r-1\",\"activationId\":\"token-1\","
        + "\"childRunId\":\"r-1.token-1\",\"cause\":\"failed\"}",
        EventBodies.of(new RunFact.ChildClosed(
            RunSamples.occurrence("system", "e"), "token-1", "r-1.token-1",
            "failed")));
    assertEquals("{\"runId\":\"r-1\",\"activationId\":\"token-1\","
        + "\"childRunId\":\"r-1.token-1\",\"reason\":\"interrupted\"}",
        EventBodies.of(new RunFact.ChildWithdrawn(
            RunSamples.occurrence("system", "e"), "token-1", "r-1.token-1",
            "interrupted")));
  }
}
