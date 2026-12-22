package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.MockedDynamo.NOW;
import static dev.processplatform.run.persistence.MockedDynamo.await;
import static dev.processplatform.run.persistence.RunSamples.ANA;
import static dev.processplatform.run.persistence.RunSamples.STORED;
import static dev.processplatform.run.persistence.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.outbox.ChangeFeed;
import dev.processplatform.outbox.ChangeLog;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.CausalChain;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.ChangeScope;
import dev.processplatform.run.core.domain.model.Occurrence;
import dev.processplatform.run.core.domain.model.ResourceChange;
import dev.processplatform.run.core.domain.model.RunFact.PauseRequested;
import dev.processplatform.run.core.domain.port.out.Changes;
import io.smallrye.mutiny.Uni;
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
        new OutboxItem.Lineage(RunSamples.context(ANA, "k-pause"),
            CausalChain.person()),
        FACT,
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
    String after = ChangeFeed
        .cursorOf(new ChangeLog.Position(NOW.minusSeconds(600), "e-0"));

    Changes.Page page = await(changes.after(WORKSPACE, Optional.of(after)));

    assertEquals(List.of(new ResourceChange("run", "r-1", 5, RUN_SCOPE,
        "run.pause-requested.v1", FACT)), page.changes());
    assertEquals(ChangeFeed.cursorOf(new ChangeLog.Position(FACT, "e-1")),
        page.cursor());
    assertFalse(page.hasMore());
    ArgumentCaptor<QueryRequest> request = ArgumentCaptor
        .forClass(QueryRequest.class);
    verify(dynamo.client).query(request.capture());
    QueryRequest sent = request.getValue();
    assertEquals("gsi5", sent.indexName());
    assertEquals("run-test", sent.tableName());
  }

  @Test
  void refusesTheCursorWithTheErrorsOfTheCore() {
    String old = ChangeFeed.cursorOf(
        new ChangeLog.Position(NOW.minus(Duration.ofDays(8)), "e-0"));
    Uni<Changes.Page> unreadable = changes.after(WORKSPACE,
        Optional.of("%%%"));
    Uni<Changes.Page> expired = changes.after(WORKSPACE, Optional.of(old));

    assertEquals(RunError.Code.INVALID_INPUT,
        assertThrows(RunError.class, () -> await(unreadable)).code());
    assertEquals(RunError.Code.CHANGES_CURSOR_EXPIRED,
        assertThrows(RunError.class, () -> await(expired)).code());
  }
}
