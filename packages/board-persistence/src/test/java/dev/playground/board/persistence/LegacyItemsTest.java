package dev.playground.board.persistence;

import static dev.playground.board.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardLabels;
import dev.playground.board.core.domain.model.BoardRules;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardFieldValues;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.Checklist;
import dev.playground.board.core.domain.model.ChildCounts;
import dev.playground.board.core.domain.model.CodePrefix;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.LegacyField;
import dev.playground.board.core.domain.model.LegacyFields;
import dev.playground.board.core.domain.model.LegacyValue;
import dev.playground.board.core.domain.model.Position;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WorkspaceId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Update;

class LegacyItemsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final String RUN = "{\"status\":\"running\",\"log\":[1.5]}";
  private static final String STEP = "{\"cardId\":\"c-9\",\"tokenId\":\"t-1\"}";
  private static final String BINDINGS = "{\"startBindings\":[]}";

  private static Card card(LegacyFields legacy) {
    return new Card(new CardId("card-1"), new BoardId("b-1"),
        new ColumnId("c-todo"), 1, Position.first(), "Comprar café", "",
        Optional.empty(), CardFieldValues.none(), List.of(), Optional.empty(),
        Checklist.none(), Optional.empty(), Optional.empty(), List.of(),
        List.of(), ChildCounts.none(), 0, Optional.empty(), new Revision(1),
        legacy);
  }

  private static Board board(LegacyFields legacy) {
    return new Board(new BoardId("b-1"), WORKSPACE, "Compras",
        CodePrefix.standard(), BoardRules.none(), Optional.empty(),
        BoardLabels.none(), 2, 1, new Revision(1), legacy);
  }

  private static LegacyFields cardFields() {
    return LegacyFields.none()
        .with(new LegacyValue(LegacyField.PROCESS, RUN))
        .with(new LegacyValue(LegacyField.STEP_OF, STEP));
  }

  private static LegacyFields boardFields() {
    return LegacyFields.none()
        .with(new LegacyValue(LegacyField.BINDINGS, BINDINGS));
  }

  @Test
  void writesAndReadsTheFieldsOfTheCardAsTheyCame() {
    CardItem item = CardItem.of(WORKSPACE, card(cardFields()),
        new Revision(1));
    Map<String, AttributeValue> stored = row(CardItem.class, item);

    assertEquals(RUN, stored.get("legacyProcess").s());
    assertEquals(STEP, stored.get("legacyStepOf").s());
    assertEquals(cardFields(), item.toCard().legacy());
  }

  @Test
  void leavesTheAbsentFieldsOutOfTheCard() {
    CardItem item = CardItem.of(WORKSPACE, card(LegacyFields.none()),
        new Revision(1));
    Map<String, AttributeValue> stored = row(CardItem.class, item);

    assertFalse(stored.containsKey("legacyProcess"));
    assertFalse(stored.containsKey("legacyStepOf"));
    assertEquals(LegacyFields.none(), item.toCard().legacy());
  }

  @Test
  void writesAndReadsTheBindingsOfTheBoard() {
    BoardItem item = BoardItem.of(board(boardFields()), new Revision(1));
    BoardItem empty = BoardItem.of(board(LegacyFields.none()),
        new Revision(1));

    assertEquals(BINDINGS,
        row(BoardItem.class, item).get("legacyBindings").s());
    assertEquals(boardFields(), item.toBoard().legacy());
    assertFalse(row(BoardItem.class, empty).containsKey("legacyBindings"));
    assertEquals(LegacyFields.none(), empty.toBoard().legacy());
  }

  @Test
  void setsTheBindingsOnlyWhenTheyChange() {
    Board without = board(LegacyFields.none());
    Board with = board(boardFields());

    Update stored = BoardConfigurationUpdate.of("t", without, with,
        new Revision(2));
    Update kept = BoardConfigurationUpdate.of("t", with, with,
        new Revision(2));
    Update cleared = BoardConfigurationUpdate.of("t", with, without,
        new Revision(2));

    assertTrue(stored.updateExpression()
        .contains("#legacyBindings = :legacyBindings"));
    assertEquals(BINDINGS,
        stored.expressionAttributeValues().get(":legacyBindings").s());
    assertFalse(kept.updateExpression().contains("legacyBindings"));
    assertTrue(cleared.updateExpression().endsWith(", #legacyBindings"));
    assertFalse(cleared.expressionAttributeValues()
        .containsKey(":legacyBindings"));
  }
}
