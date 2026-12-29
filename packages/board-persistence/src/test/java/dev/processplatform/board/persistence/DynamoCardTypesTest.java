package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.board.persistence.MockedDynamo.CONTEXT;
import static dev.processplatform.board.persistence.MockedDynamo.NONE;
import static dev.processplatform.board.persistence.MockedDynamo.assertFails;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static dev.processplatform.board.persistence.MockedDynamo.canceled;
import static dev.processplatform.board.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardField;
import dev.processplatform.board.core.domain.model.CardFieldKind;
import dev.processplatform.board.core.domain.model.CardFields;
import dev.processplatform.board.core.domain.model.CardType;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.model.Update;

class DynamoCardTypesTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId BOARD = new BoardId("b-1");
  private static final CardTypeId ORDER = new CardTypeId("t-order");
  private static final Revision SAVED = new Revision(2);
  private static final Authorship BY = MockedDynamo.by(WORKSPACE);
  private static final CardFields FIELDS = new CardFields(List.of(
      new CardField("invoice", "Nota fiscal", CardFieldKind.TEXT, List.of(),
          Optional.empty(), true),
      new CardField("amount", "Valor", CardFieldKind.NUMBER, List.of(),
          Optional.of(new BigDecimal("10.5")), false),
      new CardField("urgency", "Urgência", CardFieldKind.OPTIONS,
          List.of("baixa", "alta"), Optional.empty(), false)));

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoCardTypes types = new DynamoCardTypes(dynamo.enhanced,
      MockedDynamo.CONFIG, dynamo.records());

  private static CardType order(int usage) {
    return new CardType(ORDER, BOARD, "Pedido", Color.INFO, FIELDS, usage,
        MockedDynamo.NOW, SAVED);
  }

  private TransactWriteItem action(int index) {
    return dynamo.transaction().transactItems().get(index);
  }

  @Test
  void readsTheTypesOfTheBoardWithTheirFieldsInOrder() {
    dynamo.queryPages(QueryResponse.builder().items(List.of(
        row(CardTypeItem.class, CardTypeItem.of(WORKSPACE, order(3), SAVED))))
        .build());

    List<CardType> found = await(types.of(WORKSPACE, BOARD));

    assertEquals(List.of(order(3)), found);
    assertEquals(List.of("invoice", "amount", "urgency"),
        found.get(0).fields().names());
    QueryRequest sent = dynamo.queries().get(0);
    assertTrue(sent.consistentRead());
    assertTrue(sent.expressionAttributeValues()
        .containsValue(AttributeValue.fromS("TYPE#")));
  }

  @Test
  void findsTheTypeByItsKeyOrAnswersNothing() {
    dynamo.reads(
        row(CardTypeItem.class, CardTypeItem.of(WORKSPACE, order(0), SAVED)));

    assertEquals(order(0), await(types.find(WORKSPACE, BOARD, ORDER)));
    GetItemRequest sent = dynamo.get();
    assertEquals("WS#w-1#BOARD#b-1", sent.key().get("pk").s());
    assertEquals("TYPE#t-order", sent.key().get("sk").s());
    assertTrue(sent.consistentRead());
  }

  @Test
  void answersNothingForATypeThatIsNotThere() {
    dynamo.reads(Map.of());

    assertNull(await(types.find(WORKSPACE, BOARD, ORDER)));
  }

  @Test
  void createsTheTypeInThePartitionOfTheBoard() {
    dynamo.acceptsWrites();
    Change<CardType> fresh = CardType.create(ORDER, BOARD, "Pedido",
        Color.INFO, FIELDS, BY);

    CardType created = await(types.create(WORKSPACE, fresh, CONTEXT));

    assertEquals(new Revision(1), created.revision());
    Map<String, AttributeValue> item = action(0).put().item();
    assertEquals("TYPE#t-order", item.get("sk").s());
    assertEquals("0", item.get("usage").n());
    assertEquals("info", item.get("color").s());
    assertEquals(FIELDS, CardFields
        .fromSchema(FieldsJson.read(item.get("fieldsSchema").s())));
    assertEquals("attribute_not_exists(pk)",
        action(0).put().conditionExpression());
    assertEquals("CREATED", action(1).put().item().get("outcome").s());
    assertEquals("card-type.added.v1",
        action(2).put().item().get("type").s());
    assertEquals(3, dynamo.transaction().transactItems().size());
  }

  @Test
  void savesOnlyTheNameTheColorAndTheFieldsOverTheRevisionRead() {
    dynamo.acceptsWrites();

    CardType saved = await(types.save(WORKSPACE,
        order(4).recolor(Color.DANGER, BY), CONTEXT));

    assertEquals(SAVED.next(), saved.revision());
    assertEquals(Color.DANGER, saved.color());
    Update update = action(0).update();
    assertEquals("SET #name = :name, #color = :color,"
        + " #fieldsSchema = :fieldsSchema, #revision = :next",
        update.updateExpression());
    assertEquals("#revision = :read", update.conditionExpression());
    assertEquals("2", update.expressionAttributeValues().get(":read").n());
    assertEquals("3", update.expressionAttributeValues().get(":next").n());
    assertEquals("danger",
        update.expressionAttributeValues().get(":color").s());
    Map<String, AttributeValue> image = action(1).put().item().get("result")
        .m();
    assertEquals(saved, TableSchema.fromBean(CardTypeItem.class)
        .mapToItem(image).toCardType());
  }

  @Test
  void answersTheTypeOfTheSameRequestThatWroteFirst() {
    CardType winner = order(1);
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED, NONE));
    dynamo.reads(ReceiptItem.of(WORKSPACE, CONTEXT, Outcome.CHANGED,
        row(CardTypeItem.class, CardTypeItem.of(WORKSPACE, winner, SAVED)),
        MockedDynamo.NOW.plusSeconds(60)));

    CardType saved = await(types.save(WORKSPACE,
        order(0).rename("Compra", BY), CONTEXT));

    assertEquals(winner, saved);
  }

  @Test
  void refusesASaveOverAStaleRevision() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE, NONE));

    BoardError error = assertFails(
        types.save(WORKSPACE, order(0).rename("Compra", BY), CONTEXT));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void keepsACancellationForAnotherReason() {
    TransactionCanceledException busy = canceled("ThrottlingError", NONE,
        NONE);
    dynamo.refusesWrites(busy);
    Uni<CardType> saving = types.save(WORKSPACE,
        order(0).rename("Compra", BY), CONTEXT);

    TransactionCanceledException kept = assertThrows(
        TransactionCanceledException.class, () -> await(saving));

    assertSame(busy, kept);
  }

  @Test
  void removesTheTypeOnlyIfUnchangedAndUnused() {
    dynamo.acceptsWrites();

    await(types.delete(WORKSPACE, order(0).remove(BY), CONTEXT));

    assertEquals("TYPE#t-order", action(0).delete().key().get("sk").s());
    assertEquals("#revision = :revision AND #usage = :none",
        action(0).delete().conditionExpression());
    assertEquals("DELETED", action(1).put().item().get("outcome").s());
    assertEquals("card-type.removed.v1",
        action(2).put().item().get("type").s());
  }

  @Test
  void refusesARemovalWhenACardTookTheType() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE, NONE));

    BoardError error = assertFails(
        types.delete(WORKSPACE, order(0).remove(BY), CONTEXT));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void refusesFieldsJsonThatCannotBeWrittenOrRead() {
    Map<String, Object> unwritable = Map.of("value", new Object());

    assertThrows(IllegalStateException.class,
        () -> FieldsJson.write(unwritable));
    assertThrows(IllegalStateException.class,
        () -> FieldsJson.read("{not json"));
  }
}
