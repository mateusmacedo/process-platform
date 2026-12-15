package dev.playground.task.persistence;

import static dev.playground.task.persistence.MockedDynamo.NOW;
import static dev.playground.task.persistence.MockedDynamo.await;
import static dev.playground.task.persistence.TaskSamples.STORED;
import static dev.playground.task.persistence.TaskSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import dev.playground.task.core.domain.model.Actor;
import dev.playground.task.core.domain.model.ChangeCursor;
import dev.playground.task.core.domain.model.ChangeScope;
import dev.playground.task.core.domain.model.Occurrence;
import dev.playground.task.core.domain.model.ResourceChange;
import dev.playground.task.core.domain.model.TaskFact.TaskClaimed;
import dev.playground.task.core.domain.port.out.Changes;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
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
        FACT.plusSeconds(604800),
        OutboxItem.changeOf(TaskSamples.openTask()));
  }

  @Test
  void readsTheTaskTheFactChangedWithItsRevisionAndScope() {
    dynamo.queryPages(
        QueryResponse.builder().items(List.of(claimedEvent())).build());
    ChangeCursor after = new ChangeCursor(NOW.minusSeconds(600), "e-0");

    Changes.Page page = await(changes.after(WORKSPACE, after,
        NOW.minusSeconds(1), 100));

    assertEquals(List.of(new ResourceChange("task", "r-1.token-1", 5,
        new ChangeScope(Optional.empty(), Optional.of("c-1"),
            Optional.of("r-1"), Optional.of("r-1.token-1")),
        "task.claimed.v1", FACT)), page.changes());
    assertEquals(Optional.of(new ChangeCursor(FACT, "e-1")), page.last());
    assertFalse(page.hasMore());
    QueryRequest sent = dynamo.queries().get(0);
    assertEquals("gsi5", sent.indexName());
    assertEquals("task-test", sent.tableName());
  }
}
