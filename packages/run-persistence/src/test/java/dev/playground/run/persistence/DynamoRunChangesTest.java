package dev.playground.run.persistence;

import static dev.playground.run.persistence.MockedDynamo.NOW;
import static dev.playground.run.persistence.MockedDynamo.await;
import static dev.playground.run.persistence.RunSamples.ANA;
import static dev.playground.run.persistence.RunSamples.STORED;
import static dev.playground.run.persistence.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.playground.run.core.domain.model.Change;
import dev.playground.run.core.domain.model.ChangeCursor;
import dev.playground.run.core.domain.model.ChangeScope;
import dev.playground.run.core.domain.model.Occurrence;
import dev.playground.run.core.domain.model.ResourceChange;
import dev.playground.run.core.domain.model.RunFact.PauseRequested;
import dev.playground.run.core.domain.port.out.Changes;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

class DynamoRunChangesTest {

  private static final Instant FACT = Instant.parse("2026-12-10T11:59:00Z");
  private static final ChangeScope RUN_SCOPE = new ChangeScope(
      Optional.of("b-1"), Optional.of("c-1"), Optional.of("r-1"),
      Optional.empty());

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoRunChanges changes = new DynamoRunChanges(
      dynamo.client, MockedDynamo.CONFIG, MockedDynamo.CLOCK);

  private static Map<String, AttributeValue> pausedEvent() {
    Occurrence occurrence = new Occurrence("w-1", "r-1", "p-ana", "k-pause",
        FACT.toString());
    return OutboxItem.of(WORKSPACE,
        new PauseRequested(occurrence, Optional.empty()), "e-1", STORED,
        RunSamples.context(ANA, "k-pause"), FACT, FACT.plusSeconds(604800),
        OutboxItem.changeOf(RunSamples.activeRun()));
  }

  @Test
  void indexesEveryEventOfTheRunWithItsCardAndBoard() {
    dynamo.acceptsWrites();

    await(dynamo.runs().save(WORKSPACE,
        Change.of(RunSamples.activeRun(), new PauseRequested(
            RunSamples.occurrence("p-ana", "k-pause"), Optional.empty())),
        RunSamples.context(ANA, "k-pause")));

    Map<String, AttributeValue> event = dynamo.puts().get(2).item();
    assertEquals("WS#w-1#CHANGES", event.get("gsi5pk").s());
    assertEquals("2026-12-10T12:00:00.000000000Z#"
        + event.get("eventId").s(), event.get("gsi5sk").s());
    assertEquals("run", event.get("resourceType").s());
    assertEquals("r-1", event.get("scopeRunId").s());
    assertEquals("c-1", event.get("scopeCardId").s());
    assertEquals("b-1", event.get("scopeBoardId").s());
    assertFalse(event.containsKey("scopeTaskId"));
  }

  @Test
  void readsTheRunTheFactChangedWithItsRevisionAndScope() {
    when(dynamo.client.query(any(QueryRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(QueryResponse.builder()
            .items(List.of(pausedEvent())).build()));
    ChangeCursor after = new ChangeCursor(NOW.minusSeconds(600), "e-0");

    Changes.Page page = await(changes.after(WORKSPACE, after,
        NOW.minusSeconds(1), 100));

    assertEquals(List.of(new ResourceChange("run", "r-1", 5, RUN_SCOPE,
        "run.pause-requested.v1", FACT)), page.changes());
    assertEquals(Optional.of(new ChangeCursor(FACT, "e-1")), page.last());
    assertFalse(page.hasMore());
    ArgumentCaptor<QueryRequest> request = ArgumentCaptor
        .forClass(QueryRequest.class);
    verify(dynamo.client).query(request.capture());
    QueryRequest sent = request.getValue();
    assertEquals("gsi5", sent.indexName());
    assertEquals("run-test", sent.tableName());
  }
}
