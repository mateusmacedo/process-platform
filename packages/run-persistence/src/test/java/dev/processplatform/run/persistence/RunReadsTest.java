package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.MockedDynamo.CONFIG;
import static dev.processplatform.run.persistence.MockedDynamo.assertFails;
import static dev.processplatform.run.persistence.MockedDynamo.await;
import static dev.processplatform.run.persistence.RunSamples.CARD;
import static dev.processplatform.run.persistence.RunSamples.READ;
import static dev.processplatform.run.persistence.RunSamples.RUN;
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

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.TimelineEntry;
import dev.processplatform.run.core.domain.port.out.RunTimeline;
import dev.processplatform.run.core.domain.port.out.Runs;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

/**
 * As leituras da tabela que a API faz: as listas de execuções pelos índices e
 * a linha do tempo da partição da execução.
 */
class RunReadsTest {

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoRuns runs = dynamo.runs();
  private final DynamoRunTimeline timeline = new DynamoRunTimeline(
      dynamo.client, CONFIG);

  private void answers(List<Map<String, AttributeValue>> items,
      Map<String, AttributeValue> lastKey) {
    QueryResponse.Builder response = QueryResponse.builder().items(items);
    if (lastKey != null) {
      response.lastEvaluatedKey(lastKey);
    }
    when(dynamo.client.query(any(QueryRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(response.build()));
  }

  private QueryRequest sent() {
    ArgumentCaptor<QueryRequest> sent = ArgumentCaptor
        .forClass(QueryRequest.class);
    verify(dynamo.client).query(sent.capture());
    return sent.getValue();
  }

  private static Map<String, AttributeValue> stored() {
    return RunItem.of(WORKSPACE, RunSamples.activeRun(), STORED);
  }

  private static Map<String, AttributeValue> keysOf(
      Map<String, AttributeValue> item, String index) {
    return Map.of("pk", item.get("pk"), "sk", item.get("sk"), index + "pk",
        item.get(index + "pk"), index + "sk", item.get(index + "sk"));
  }

  private static Map<String, AttributeValue> entry(int position) {
    RunFact paused = new RunFact.RunPaused(
        RunSamples.occurrence("p-ana", "k-pause"));
    return TimelineItem.of(WORKSPACE, RUN, paused, "evt-" + position, STORED,
        position, RunSamples.context(RunSamples.ANA, "k-pause"));
  }

  private static String encoded(String text) {
    return Base64.getUrlEncoder().withoutPadding()
        .encodeToString(text.getBytes(StandardCharsets.UTF_8));
  }

  @Test
  void listsTheRunsOfALifecycleFromTheWorkspaceIndex() {
    Map<String, AttributeValue> item = stored();
    answers(List.of(item), keysOf(item, "gsi1"));

    Runs.Results page = await(runs.list(WORKSPACE, new Runs.Listing(
        Optional.of(Lifecycle.ACTIVE), Optional.empty(), null, 20)));

    QueryRequest query = sent();
    assertEquals("gsi1", query.indexName());
    assertEquals("gsi1pk = :partition AND begins_with(gsi1sk, :state)",
        query.keyConditionExpression());
    assertEquals("WS#w-1#RUNS",
        query.expressionAttributeValues().get(":partition").s());
    assertEquals("active#",
        query.expressionAttributeValues().get(":state").s());
    assertEquals(20, query.limit());
    assertEquals(List.of(RunSamples.revised(RunSamples.activeRun(), STORED)),
        page.runs());
    assertNotNull(page.nextCursor());
  }

  @Test
  void continuesFromTheCursorOfThePreviousPage() {
    Map<String, AttributeValue> item = stored();
    String cursor = new RunListing("gsi1", "WS#w-1#RUNS", Optional.empty())
        .cursorAfter(keysOf(item, "gsi1"));
    answers(List.of(), null);

    Runs.Results page = await(runs.list(WORKSPACE, new Runs.Listing(
        Optional.empty(), Optional.empty(), cursor, 20)));

    QueryRequest query = sent();
    assertEquals("gsi1pk = :partition", query.keyConditionExpression());
    assertEquals(keysOf(item, "gsi1"), query.exclusiveStartKey());
    assertEquals(List.of(), page.runs());
    assertNull(page.nextCursor());
  }

  @Test
  void listsTheRunsOfACardFromTheCardIndex() {
    answers(List.of(), Map.of());

    Runs.Results page = await(runs.list(WORKSPACE, new Runs.Listing(
        Optional.empty(), Optional.of(CARD), null, 20)));

    QueryRequest query = sent();
    assertEquals("gsi2", query.indexName());
    assertEquals("gsi2pk = :partition", query.keyConditionExpression());
    assertEquals("WS#w-1#CARD#c-1#RUNS",
        query.expressionAttributeValues().get(":partition").s());
    assertNull(page.nextCursor());
  }

  @Test
  void refusesACursorOfAnotherList() {
    String otherWorkspace = encoded("a\nb\nWS#w-2#RUNS\nactive#x");
    String otherLifecycle = encoded("a\nb\nWS#w-1#RUNS\nclosed#x");
    String malformed = "%%%";
    String incomplete = encoded("a\nb");

    for (String cursor : List.of(otherWorkspace, otherLifecycle, malformed,
        incomplete)) {
      Runs.Listing listing = new Runs.Listing(Optional.of(Lifecycle.ACTIVE),
          Optional.empty(), cursor, 20);
      RunError error = assertFails(runs.list(WORKSPACE, listing));
      assertEquals(RunError.Code.INVALID_INPUT, error.code());
    }
  }

  @Test
  void readsTheTimelineFromTheNewestWithAStrongRead() {
    Map<String, AttributeValue> newest = entry(1);
    answers(List.of(newest, entry(0)),
        Map.of("pk", newest.get("pk"), "sk", newest.get("sk")));

    RunTimeline.Results page = await(timeline.list(WORKSPACE,
        new RunTimeline.Listing(RUN, null, 20)));

    QueryRequest query = sent();
    assertFalse(query.scanIndexForward());
    assertTrue(query.consistentRead());
    assertNull(query.indexName());
    assertEquals("WS#w-1#RUN#r-1",
        query.expressionAttributeValues().get(":partition").s());
    assertEquals("TIMELINE#",
        query.expressionAttributeValues().get(":prefix").s());
    assertEquals(List.of("evt-1", "evt-0"),
        page.entries().stream().map(TimelineEntry::eventId).toList());
    TimelineEntry first = page.entries().get(0);
    assertEquals("run.paused.v1", first.type());
    assertEquals("p-ana", first.actor());
    assertEquals(Instant.parse("2026-12-10T12:00:00Z"), first.occurredAt());
    assertEquals("corr-1", first.correlationId());
    assertEquals("k-pause", first.causationId());
    assertEquals("{\"runId\":\"r-1\"}", first.body());
    assertEquals(encoded(newest.get("sk").s()), page.nextCursor());
  }

  @Test
  void continuesTheTimelineFromTheCursor() {
    String sort = entry(3).get("sk").s();
    answers(List.of(), null);

    RunTimeline.Results page = await(timeline.list(WORKSPACE,
        new RunTimeline.Listing(RUN, encoded(sort), 20)));

    assertEquals(Map.of("pk", AttributeValue.fromS("WS#w-1#RUN#r-1"), "sk",
        AttributeValue.fromS(sort)), sent().exclusiveStartKey());
    assertNull(page.nextCursor());
  }

  @Test
  void refusesACursorThatIsNotOfTheTimeline() {
    for (String cursor : List.of("%%%", encoded("RUN"),
        encoded("TIMELINE#"))) {
      RunTimeline.Listing listing = new RunTimeline.Listing(RUN, cursor, 20);
      RunError error = assertThrows(RunError.class,
          () -> timeline.list(WORKSPACE, listing));
      assertEquals(RunError.Code.INVALID_INPUT, error.code());
    }
  }

  @Test
  void keepsTheTimelineOfTheRevisionsInTheOrderTheyWereWritten() {
    String earlier = RunTable.timeline(READ, 9);
    String later = RunTable.timeline(STORED, 0);

    assertTrue(earlier.compareTo(later) < 0);
    assertTrue(RunTable.timeline(STORED, 2)
        .compareTo(RunTable.timeline(STORED, 10)) < 0);
  }

  @Test
  void readsTheRunOfTheIndexItem() {
    ProcessRun run = RunItem.toRun(stored());

    assertEquals(STORED, run.revision());
  }
}
