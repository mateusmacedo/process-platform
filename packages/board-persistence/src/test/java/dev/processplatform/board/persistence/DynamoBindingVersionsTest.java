package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.MockedDynamo.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BindingTrigger;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardTypeMatch;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.ManualColumnChanges;
import dev.processplatform.board.core.domain.model.MilestoneColumn;
import dev.processplatform.board.core.domain.model.ProcessVersionRef;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;

class DynamoBindingVersionsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId BOARD = new BoardId("b-1");
  private static final BindingKey REVIEW = new BindingKey("contract-review");
  private static final BoardBindingVersion PINNED = new BoardBindingVersion(
      BOARD, REVIEW, 3,
      new BindingTerms(new BindingTrigger.ByColumn(new ColumnId("c-todo"),
          CardTypeMatch.any()), new ProcessVersionRef("proc-1", 5),
          List.of(new MilestoneColumn("Aprovado", new ColumnId("c-done"))),
          List.of(new ColumnId("c-done")), ManualColumnChanges.BLOCKED),
      "p-ana", MockedDynamo.NOW);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoBindings bindings = new DynamoBindings(dynamo.enhanced,
      MockedDynamo.CONFIG, dynamo.records());

  @Test
  void readsTheVersionThatTheReservationPinnedByItsKey() {
    dynamo.reads(MockedDynamo.row(BindingItem.class,
        BindingItem.kept(WORKSPACE, PINNED)));

    BoardBindingVersion found = await(
        bindings.version(WORKSPACE, BOARD, REVIEW, 3));

    assertEquals(PINNED, found);
    assertEquals("WS#w-1#BOARD#b-1", dynamo.get().key().get("pk").s());
    assertEquals("BINDINGVERSION#contract-review#0000000003",
        dynamo.get().key().get("sk").s());
  }

  @Test
  void findsNoVersionThatWasNeverActivated() {
    when(dynamo.client.getItem(any(GetItemRequest.class)))
        .thenReturn(CompletableFuture
            .completedFuture(GetItemResponse.builder().build()));

    assertNull(await(bindings.version(WORKSPACE, BOARD, REVIEW, 9)));
  }
}
