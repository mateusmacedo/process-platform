package dev.playground.board.persistence;

import static dev.playground.board.persistence.MockedDynamo.NOW;
import static dev.playground.board.persistence.MockedDynamo.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import dev.playground.board.core.domain.model.ChangeCursor;
import dev.playground.board.core.domain.model.ChangeScope;
import dev.playground.board.core.domain.model.ResourceChange;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Changes;
import dev.playground.outbox.ChangeLog;
import dev.playground.outbox.Messages;
import dev.playground.outbox.OutboxEvent;
import dev.playground.outbox.OutboxItem;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

class DynamoBoardChangesTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final Instant MOVED = NOW.minusSeconds(30);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoBoardChanges changes = new DynamoBoardChanges(
      dynamo.client, MockedDynamo.CONFIG, MockedDynamo.CLOCK);

  private static Map<String, AttributeValue> movedEvent() {
    OutboxEvent event = new OutboxEvent("e-1", "card.moved.v1", "w-1",
        "card-7", 4, "p-ana", "req-1", "key-1", "board", MOVED.toString(),
        "{}");
    return OutboxItem.of("w-1", event, MOVED, MOVED.plusSeconds(604800),
        Messages.withSchemas(), new ChangeLog.Entry("card",
            ChangeLog.Scope.NONE.withBoard("b-1").withCard("card-7")));
  }

  @Test
  void readsTheResourceTheFactChangedWithItsRevisionAndScope() {
    dynamo.queryPages(
        QueryResponse.builder().items(List.of(movedEvent())).build());
    ChangeCursor after = new ChangeCursor(NOW.minusSeconds(600), "e-0");

    Changes.Page page = await(changes.after(WORKSPACE, after,
        NOW.minusSeconds(1), 100));

    assertEquals(List.of(new ResourceChange("card", "card-7", 4,
        new ChangeScope(Optional.of("b-1"), Optional.of("card-7"),
            Optional.empty(), Optional.empty()),
        "card.moved.v1", MOVED)), page.changes());
    assertEquals(Optional.of(new ChangeCursor(MOVED, "e-1")), page.last());
    assertFalse(page.hasMore());
    QueryRequest sent = dynamo.queries().get(0);
    assertEquals("gsi5", sent.indexName());
    assertEquals(MockedDynamo.CONFIG.value(), sent.tableName());
  }
}
