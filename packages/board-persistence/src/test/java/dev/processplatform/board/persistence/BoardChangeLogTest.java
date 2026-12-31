package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.MockedDynamo.CONTEXT;
import static dev.processplatform.board.persistence.MockedDynamo.NOW;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardFact;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardFields;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardType;
import dev.processplatform.board.core.domain.model.CardTypeFact;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.ChildCounts;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnFact;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.RelationChange;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O recurso e o escopo do registro de mudanças que cada gravação do quadro
 * deixa no evento da outbox, com o quadro do agregado que ela já tem.
 */
class BoardChangeLogTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId PURCHASES = new BoardId("b-compras");
  private static final BoardId PEOPLE = new BoardId("b-pessoas");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final Authorship BY = MockedDynamo.by(WORKSPACE);

  private final MockedDynamo dynamo = new MockedDynamo();

  private static Board board(BoardId id, String name, CodePrefix prefix) {
    return new Board(id, WORKSPACE, name, prefix, BoardRules.none(),
        Optional.empty(), BoardLabels.none(), 9, 8, new Revision(1));
  }

  private static Card card(String id, BoardId board, long revision) {
    return new Card(new CardId(id), board, TODO, 3, Position.first(), id, "",
        Optional.empty(), CardFieldValues.none(), List.of(), Optional.empty(),
        Checklist.none(), Optional.empty(), Optional.empty(), List.of(),
        List.of(), ChildCounts.none(), 0, Optional.empty(),
        new Revision(revision));
  }

  private static Column doing() {
    return new Column(new ColumnId("c-doing"), PURCHASES, "Fazendo",
        Position.first(), Optional.empty(), false, false, 0, Optional.empty(),
        new Revision(2));
  }

  private Map<String, AttributeValue> event(int index) {
    return dynamo.transaction().transactItems().get(index).put().item();
  }

  @Test
  void eachEndOfARelationBetweenBoardsKeepsItsOwnBoard() {
    dynamo.acceptsWrites();
    RelationChange link = RelationChange.link(card("card-1", PURCHASES, 2),
        board(PURCHASES, "Compras", CodePrefix.standard()),
        card("card-2", PEOPLE, 5),
        board(PEOPLE, "Pessoas", new CodePrefix("PES")), BY);

    await(new DynamoCards(dynamo.enhanced, MockedDynamo.CONFIG,
        dynamo.records()).relate(WORKSPACE, link, CONTEXT));

    Map<String, AttributeValue> first = event(3);
    Map<String, AttributeValue> second = event(5);
    assertEquals("card", first.get("resourceType").s());
    assertEquals("card-1", first.get("scopeCardId").s());
    assertEquals("b-compras", first.get("scopeBoardId").s());
    assertEquals("card-2", second.get("scopeCardId").s());
    assertEquals("b-pessoas", second.get("scopeBoardId").s());
  }

  @Test
  void theColumnKeepsItsBoardAlsoWhenItIsRemoved() {
    dynamo.acceptsWrites();
    DynamoColumns columns = new DynamoColumns(dynamo.enhanced,
        MockedDynamo.CONFIG, dynamo.records());

    await(columns.delete(WORKSPACE, Change.of(doing(),
        new ColumnFact.ColumnRemoved(BY.occurrence("c-doing"))),
        Revision.unsaved(),
        CONTEXT));

    Map<String, AttributeValue> removed = event(3);
    assertEquals("column.removed.v1", removed.get("type").s());
    assertEquals("column", removed.get("resourceType").s());
    assertEquals("b-compras", removed.get("scopeBoardId").s());
    assertFalse(removed.containsKey("scopeCardId"));
  }

  @Test
  void theCardTypeIsAChangeOfItsBoard() {
    dynamo.acceptsWrites();
    CardType order = new CardType(new CardTypeId("t-order"), PURCHASES,
        "Pedido", Color.INFO, CardFields.none(), 0, NOW,
        new Revision(2));

    await(new DynamoCardTypes(dynamo.enhanced, MockedDynamo.CONFIG,
        dynamo.records()).delete(WORKSPACE,
            Change.of(order,
                new CardTypeFact.CardTypeRemoved(BY.occurrence("t-order"))),
            CONTEXT));

    Map<String, AttributeValue> removed = event(2);
    assertEquals("board", removed.get("resourceType").s());
    assertEquals("t-order", removed.get("aggregateId").s());
    assertEquals("b-compras", removed.get("scopeBoardId").s());
  }

  @Test
  void theFactOfTheBoardIndexesTheBoardWithTheInstantOfTheFact() {
    dynamo.acceptsWrites();

    await(dynamo.records().commit(List.of(),
        new CommandRecords.Written(WORKSPACE, CONTEXT,
            List.of(new BoardFact.BoardRenamed(BY.occurrence("b-compras"),
                "Vendas")),
            new Revision(4), Outcome.CHANGED, Map.of()),
        canceled -> canceled));

    Map<String, AttributeValue> renamed = event(1);
    assertEquals("WS#w-1#CHANGES", renamed.get("gsi5pk").s());
    assertEquals("2026-12-05T12:00:00.000000000Z#"
        + renamed.get("eventId").s(), renamed.get("gsi5sk").s());
    assertEquals("board", renamed.get("resourceType").s());
    assertEquals("b-compras", renamed.get("scopeBoardId").s());
  }
}
