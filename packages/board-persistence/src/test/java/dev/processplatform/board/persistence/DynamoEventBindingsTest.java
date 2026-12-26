package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.board.persistence.MockedDynamo.CONTEXT;
import static dev.processplatform.board.persistence.MockedDynamo.NONE;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static dev.processplatform.board.persistence.MockedDynamo.canceled;
import static dev.processplatform.board.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BindingFact.BindingActivated;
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
import dev.processplatform.board.core.domain.model.ProcessStart;
import dev.processplatform.board.core.domain.model.ProcessVersionRef;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Delete;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/** O vínculo por evento na tabela: o que ele guarda e o que ele reserva. */
class DynamoEventBindingsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId BOARD = new BoardId("b-1");
  private static final BindingKey ORDERS = new BindingKey("pedidos");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final Authorship BY = MockedDynamo.by(WORKSPACE);
  private static final ProcessStart MONTHLY = new ProcessStart("start-month",
      "Todo mês", ProcessStart.Kind.TIMER, Optional.of("def-month"),
      Optional.empty());
  private static final ProcessStart ORDERED = new ProcessStart("start-order",
      "Pedido chegou", ProcessStart.Kind.MESSAGE, Optional.of("def-order"),
      Optional.of("pedido-recebido"));
  private static final String PROCESS_CLAIM = "WS#w-1#EVENTSTART#PROCESS#proc-1";
  private static final String MESSAGE_CLAIM = "WS#w-1#EVENTSTART#MESSAGE#pedido-recebido";

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoBindings bindings = new DynamoBindings(dynamo.enhanced,
      MockedDynamo.CONFIG, dynamo.records());

  private static BindingTerms terms(BindingTrigger trigger) {
    return new BindingTerms(trigger, new ProcessVersionRef("proc-1", 5),
        List.of(), List.of(), ManualColumnChanges.ALLOWED);
  }

  private static BoardBindingVersion version(int number,
      ProcessStart... starts) {
    return new BoardBindingVersion(BOARD, ORDERS, number,
        terms(new BindingTrigger.ByEvent(TODO)), "p-ana", MockedDynamo.NOW,
        true, List.of(starts));
  }

  private static Change<BoardBindingVersion> activated(
      BoardBindingVersion binding) {
    return Change.of(binding,
        new BindingActivated(BY.occurrence(binding.aggregateId()), "b-1",
            "pedidos", binding.version(), "proc-1", 5, "event"));
  }

  private Uni<BoardBindingVersion> activating(
      Optional<BoardBindingVersion> previous, BoardBindingVersion next) {
    return bindings.activate(WORKSPACE, activated(next),
        EventStartClaim.Changes.between(previous, next), CONTEXT);
  }

  private TransactWriteItem action(int index) {
    return dynamo.transaction().transactItems().get(index);
  }

  @Test
  void keepsTheEventStartsInTheItemAndReadsThemBack() {
    BoardBindingVersion binding = version(1, MONTHLY, ORDERED);

    BindingItem item = BindingItem.inUse(WORKSPACE, binding);

    assertEquals("event", item.getTrigger());
    assertNull(item.getStartNodeId());
    assertEquals(binding, item.toBinding());
  }

  @Test
  void keepsTheStartTheColumnBindingChose() {
    BoardBindingVersion binding = new BoardBindingVersion(BOARD, ORDERS, 1,
        terms(new BindingTrigger.ByColumn(TODO, CardTypeMatch.any(),
            Optional.of("start-desk"))),
        "p-ana", MockedDynamo.NOW);

    BindingItem item = BindingItem.inUse(WORKSPACE, binding);

    assertEquals("start-desk", item.getStartNodeId());
    assertNull(item.getTrigger());
    assertNull(item.getEventStarts());
    assertEquals(binding, item.toBinding());
  }

  @Test
  void refusesStartsStoredOutsideJson() {
    BindingItem broken = BindingItem.inUse(WORKSPACE, version(1, MONTHLY));
    broken.setEventStarts("{");

    assertThrows(IllegalStateException.class, broken::toBinding);
  }

  @Test
  void reservesTheProcessAndTheMessageInTheSameTransaction() {
    dynamo.acceptsWrites();

    await(activating(Optional.empty(), version(1, MONTHLY, ORDERED)));

    Put process = action(2).put();
    assertEquals(PROCESS_CLAIM, process.item().get("pk").s());
    assertEquals("OWNER", process.item().get("sk").s());
    assertEquals("b-1", process.item().get("boardId").s());
    assertEquals("pedidos", process.item().get("bindingKey").s());
    assertEquals("attribute_not_exists(pk) OR (#boardId = :boardId"
        + " AND #bindingKey = :bindingKey)", process.conditionExpression());
    assertEquals("b-1",
        process.expressionAttributeValues().get(":boardId").s());
    assertEquals(MESSAGE_CLAIM, action(3).put().item().get("pk").s());
  }

  @Test
  void deletesWhatTheNewVersionNoLongerReserves() {
    dynamo.acceptsWrites();

    await(activating(Optional.of(version(1, ORDERED)), version(2, MONTHLY)));

    assertEquals(PROCESS_CLAIM, action(2).put().item().get("pk").s());
    Delete released = action(3).delete();
    assertEquals(MESSAGE_CLAIM, released.key().get("pk").s());
    assertTrue(released.conditionExpression()
        .startsWith("attribute_not_exists(pk) OR"));
  }

  @Test
  void deletesTheReservationsWithTheRemoval() {
    dynamo.acceptsWrites();
    BoardBindingVersion inUse = version(1, ORDERED);
    Change<BoardBindingVersion> removal = inUse.removed(BY);

    await(bindings.remove(WORKSPACE, removal, EventStartClaim.Changes
        .between(Optional.of(inUse), removal.state()), CONTEXT));

    assertEquals(PROCESS_CLAIM, action(2).delete().key().get("pk").s());
    assertEquals(MESSAGE_CLAIM, action(3).delete().key().get("pk").s());
    assertEquals("binding.removed.v1",
        action(5).put().item().get("type").s());
  }

  @Test
  void asksToReadAgainWhenAnotherBindingReservedFirst() {
    dynamo.refusesWrites(
        canceled(NONE, NONE, CONDITION_FAILED, NONE, NONE, NONE));
    Uni<BoardBindingVersion> activating = activating(Optional.empty(),
        version(1, ORDERED));

    BoardError refused = assertThrows(BoardError.class,
        () -> await(activating));

    assertEquals(BoardError.Code.PRECONDITION_FAILED, refused.code());
  }

  @Test
  void readsTheOwnersOfWhatIsTakenAndSkipsWhatIsFree() {
    EventStartClaim process = new EventStartClaim(
        EventStartClaim.Subject.PROCESS, "proc-1", BOARD, ORDERS);
    EventStartClaim message = new EventStartClaim(
        EventStartClaim.Subject.MESSAGE, "pedido-recebido", BOARD, ORDERS);
    EventStartClaim owner = new EventStartClaim(
        EventStartClaim.Subject.MESSAGE, "pedido-recebido",
        new BoardId("b-2"), new BindingKey("vendas"));
    stored(Map.of(MESSAGE_CLAIM,
        row(EventStartItem.class, EventStartItem.of(WORKSPACE, owner))));

    assertEquals(List.of(owner), await(
        bindings.owners(WORKSPACE, List.of(process, message))));
  }

  @Test
  void keepsTheItemOfABindingWithoutTheNewAttributes() {
    BoardBindingVersion binding = new BoardBindingVersion(BOARD, ORDERS, 1,
        terms(new BindingTrigger.ByColumn(TODO, CardTypeMatch.any())),
        "p-ana", MockedDynamo.NOW);

    Map<String, AttributeValue> item = row(BindingItem.class,
        BindingItem.inUse(WORKSPACE, binding));

    assertFalse(item.containsKey("trigger"));
    assertFalse(item.containsKey("startNodeId"));
    assertFalse(item.containsKey("eventStarts"));
  }

  private void stored(Map<String, Map<String, AttributeValue>> rows) {
    when(dynamo.client.getItem(any(GetItemRequest.class)))
        .thenAnswer(call -> {
          GetItemRequest request = call.getArgument(0);
          assertTrue(request.consistentRead());
          Map<String, AttributeValue> found = rows
              .get(request.key().get("pk").s());
          GetItemResponse.Builder response = GetItemResponse.builder();
          return CompletableFuture.completedFuture(found == null
              ? response.build()
              : response.item(found).build());
        });
  }
}
