package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.MockedDynamo.CONTEXT;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static dev.processplatform.board.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BindingTrigger;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardTypeMatch;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.EventStartClaim;
import dev.processplatform.board.core.domain.model.ManualColumnChanges;
import dev.processplatform.board.core.domain.model.ProcessVersionRef;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

class DynamoBindingRemovalsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId BOARD = new BoardId("b-1");
  private static final BindingKey REVIEW = new BindingKey("contract-review");
  private static final Authorship BY = MockedDynamo.by(WORKSPACE);
  private static final BindingTerms PLAIN = new BindingTerms(
      new BindingTrigger.ByColumn(new ColumnId("c-todo"), CardTypeMatch.any()),
      new ProcessVersionRef("proc-1", 5), List.of(), List.of(),
      ManualColumnChanges.ALLOWED);
  private static final BoardBindingVersion IN_USE = new BoardBindingVersion(
      BOARD, REVIEW, 2, PLAIN, "p-ana", MockedDynamo.NOW);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoBindings bindings = new DynamoBindings(dynamo.enhanced,
      MockedDynamo.CONFIG, dynamo.records());

  private TransactWriteItem action(int index) {
    return dynamo.transaction().transactItems().get(index);
  }

  @Test
  void readsTheHeadOfTheKeyEvenWhenTheBindingWasRemoved() {
    Change<BoardBindingVersion> removal = IN_USE.removed(BY);
    dynamo.reads(row(BindingItem.class,
        BindingItem.inUse(WORKSPACE, removal.state())));

    BoardBindingVersion head = await(bindings.head(WORKSPACE, BOARD, REVIEW));

    assertEquals(removal.state(), head);
    assertFalse(head.active());
    assertEquals("BINDING#contract-review", dynamo.get().key().get("sk").s());
    assertTrue(dynamo.get().consistentRead());
  }

  @Test
  void leavesTheRemovedBindingOutOfTheBindingsInUse() {
    BoardBindingVersion other = new BoardBindingVersion(BOARD,
        new BindingKey("aprovacao"), 1, PLAIN, "p-ana", MockedDynamo.NOW);
    dynamo.queryPages(QueryResponse.builder()
        .items(List.of(
            row(BindingItem.class, BindingItem.inUse(WORKSPACE, other)),
            row(BindingItem.class,
                BindingItem.inUse(WORKSPACE, IN_USE.removed(BY).state()))))
        .build());

    assertEquals(List.of(other), await(bindings.current(WORKSPACE, BOARD)));
  }

  @Test
  void writesTheInactiveVersionOverTheVersionInUse() {
    dynamo.acceptsWrites();

    BoardBindingVersion saved = await(
        bindings.remove(WORKSPACE, IN_USE.removed(BY),
            EventStartClaim.Changes.none(), CONTEXT));

    assertEquals(3, saved.version());
    Map<String, AttributeValue> head = action(0).put().item();
    assertEquals("BINDING#contract-review", head.get("sk").s());
    assertTrue(head.get("inactive").bool());
    assertEquals("2",
        action(0).put().expressionAttributeValues().get(":revision").n());
    assertEquals("BINDINGVERSION#contract-review#0000000003",
        action(1).put().item().get("sk").s());
    assertEquals("attribute_not_exists(pk)",
        action(1).put().conditionExpression());
    assertEquals("binding.removed.v1",
        action(3).put().item().get("type").s());
  }

  @Test
  void keepsTheMarkOnlyInTheInactiveVersion() {
    Map<String, AttributeValue> inUse = row(BindingItem.class,
        BindingItem.kept(WORKSPACE, IN_USE));
    Map<String, AttributeValue> removed = row(BindingItem.class,
        BindingItem.kept(WORKSPACE, IN_USE.removed(BY).state()));

    assertFalse(inUse.containsKey("inactive"));
    assertTrue(DynamoBindings.BINDING_SCHEMA.mapToItem(inUse).toBinding()
        .active());
    assertFalse(DynamoBindings.BINDING_SCHEMA.mapToItem(removed).toBinding()
        .active());
  }
}
