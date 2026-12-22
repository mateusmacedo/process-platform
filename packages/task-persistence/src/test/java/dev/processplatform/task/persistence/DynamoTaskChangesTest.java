package dev.processplatform.task.persistence;

import static dev.processplatform.task.persistence.MockedDynamo.NOW;
import static dev.processplatform.task.persistence.MockedDynamo.await;
import static dev.processplatform.task.persistence.TaskSamples.STORED;
import static dev.processplatform.task.persistence.TaskSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.outbox.ChangeFeed;
import dev.processplatform.outbox.ChangeLog;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.ChangeScope;
import dev.processplatform.task.core.domain.model.Occurrence;
import dev.processplatform.task.core.domain.model.ResourceChange;
import dev.processplatform.task.core.domain.model.TaskFact.TaskClaimed;
import dev.processplatform.task.core.domain.port.out.Changes;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

class DynamoTaskChangesTest {

  private static final Instant FACT = Instant.parse("2026-12-10T11:59:00Z");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoTaskChanges changes = new DynamoTaskChanges(
      dynamo.client, MockedDynamo.CONFIG, MockedDynamo.CLOCK);

  private static Map<String, AttributeValue> claimedEvent() {
    Occurrence occurrence = new Occurrence("w-1", "r-1.token-1", "p-ana",
        "k-1", FACT.toString());
    return OutboxItem.of(WORKSPACE, new TaskClaimed(occurrence), "e-1", STORED,
        TaskSamples.context(Actor.system(), "k-1"), FACT,
        OutboxItem.changeOf(TaskSamples.openTask()));
  }

  @Test
  void readsTheTaskTheFactChangedWithItsRevisionAndScope() {
    dynamo.queryPages(
        QueryResponse.builder().items(List.of(claimedEvent())).build());
    String after = ChangeFeed
        .cursorOf(new ChangeLog.Position(NOW.minusSeconds(600), "e-0"));

    Changes.Page page = await(changes.after(WORKSPACE, Optional.of(after)));

    assertEquals(List.of(new ResourceChange("task", "r-1.token-1", 5,
        new ChangeScope(Optional.empty(), Optional.of("c-1"),
            Optional.of("r-1"), Optional.of("r-1.token-1")),
        "task.claimed.v1", FACT)), page.changes());
    assertEquals(ChangeFeed.cursorOf(new ChangeLog.Position(FACT, "e-1")),
        page.cursor());
    assertFalse(page.hasMore());
    QueryRequest sent = dynamo.queries().get(0);
    assertEquals("gsi5", sent.indexName());
    assertEquals("task-test", sent.tableName());
  }

  @Test
  void refusesTheCursorWithTheErrorsOfTheCore() {
    String old = ChangeFeed.cursorOf(
        new ChangeLog.Position(NOW.minus(Duration.ofDays(8)), "e-0"));
    Uni<Changes.Page> unreadable = changes.after(WORKSPACE,
        Optional.of("%%%"));
    Uni<Changes.Page> expired = changes.after(WORKSPACE, Optional.of(old));

    assertEquals(TaskError.Code.INVALID_INPUT,
        assertThrows(TaskError.class, () -> await(unreadable)).code());
    assertEquals(TaskError.Code.CHANGES_CURSOR_EXPIRED,
        assertThrows(TaskError.class, () -> await(expired)).code());
  }
}
