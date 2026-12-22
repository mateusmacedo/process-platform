package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.MockedDynamo.NOW;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.ChangeScope;
import dev.processplatform.board.core.domain.model.ResourceChange;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Changes;
import dev.processplatform.outbox.ChangeFeed;
import dev.processplatform.outbox.ChangeLog;
import dev.processplatform.outbox.Messages;
import dev.processplatform.outbox.OutboxEvent;
import dev.processplatform.outbox.OutboxItem;
import io.smallrye.mutiny.Uni;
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
    String after = ChangeFeed
        .cursorOf(new ChangeLog.Position(NOW.minusSeconds(600), "e-0"));

    Changes.Page page = await(changes.after(WORKSPACE, Optional.of(after)));

    assertEquals(List.of(new ResourceChange("card", "card-7", 4,
        new ChangeScope(Optional.of("b-1"), Optional.of("card-7"),
            Optional.empty(), Optional.empty()),
        "card.moved.v1", MOVED)), page.changes());
    assertEquals(ChangeFeed.cursorOf(new ChangeLog.Position(MOVED, "e-1")),
        page.cursor());
    assertFalse(page.hasMore());
    QueryRequest sent = dynamo.queries().get(0);
    assertEquals("gsi5", sent.indexName());
    assertEquals(MockedDynamo.CONFIG.value(), sent.tableName());
  }

  @Test
  void refusesTheCursorWithTheErrorsOfTheCore() {
    String old = ChangeFeed.cursorOf(
        new ChangeLog.Position(NOW.minus(Duration.ofDays(8)), "e-0"));
    Uni<Changes.Page> unreadable = changes.after(WORKSPACE,
        Optional.of("%%%"));
    Uni<Changes.Page> expired = changes.after(WORKSPACE, Optional.of(old));

    assertEquals(BoardError.Code.INVALID_INPUT,
        assertThrows(BoardError.class, () -> await(unreadable)).code());
    assertEquals(BoardError.Code.CHANGES_CURSOR_EXPIRED,
        assertThrows(BoardError.class, () -> await(expired)).code());
  }
}
