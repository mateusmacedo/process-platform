package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.MockedDynamo.row;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardMove;
import dev.processplatform.board.core.domain.model.CardSearch;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.ChildCounts;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.Slot;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Cards;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

/** Os cartões, as colunas e as páginas dos testes do adaptador dos cartões. */
final class CardSamples {

  static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  static final BoardId BOARD = new BoardId("b-1");
  static final ColumnId TODO = new ColumnId("c-todo");
  static final ColumnId DOING = new ColumnId("c-doing");
  static final CardId COFFEE = new CardId("card-1");
  static final String IN_TODO = "WS#w-1#BOARD#b-1#COLUMN#c-todo";
  static final Revision SAVED = new Revision(2);
  static final CardSearch EVERY_CARD = CardSearch.of(null,
      CodePrefix.standard());
  static final Authorship BY = MockedDynamo.by(WORKSPACE);
  static final TableSchema<CardItem> CARD_ITEMS = TableSchema
      .fromBean(CardItem.class);
  static final CardTypeId ORDER = new CardTypeId("t-order");
  static final CardTypeId ASSET = new CardTypeId("t-asset");

  private CardSamples() {
  }

  static Card card(CardId id, String title, Position position,
      long number) {
    return new Card(id, BOARD, TODO, number, position, title, "",
        Optional.empty(), CardFieldValues.none(), List.of(), Optional.empty(),
        Checklist.none(), Optional.empty(),
        Optional.empty(), 0, SAVED);
  }

  static Card coffee() {
    return card(COFFEE, "Comprar café", Position.first(), 7);
  }

  static Map<String, AttributeValue> stored(Card card) {
    return row(CardItem.class, CardItem.of(WORKSPACE, card, card.revision()));
  }

  static Map<String, AttributeValue> lastKey(Card card) {
    return Map.of("pk",
        AttributeValue.fromS("WS#w-1#CARD#" + card.id().value()),
        "sk", AttributeValue.fromS("CARD"), "gsi1pk",
        AttributeValue.fromS(IN_TODO), "gsi1sk", AttributeValue.fromS(
            card.position().value() + "#" + card.id().value()));
  }

  static QueryResponse page(List<Card> found,
      Map<String, AttributeValue> last) {
    List<Map<String, AttributeValue>> rows = new ArrayList<>();
    for (Card card : found) {
      rows.add(stored(card));
    }
    QueryResponse.Builder page = QueryResponse.builder().items(rows);
    if (last != null) {
      page.lastEvaluatedKey(last);
    }
    return page.build();
  }

  static Cards.Listing listing(CardSearch search, String cursor,
      int limit) {
    return new Cards.Listing(BOARD, TODO, search, cursor, limit);
  }

  static Cards.NewCard creation() {
    Board counted = new Board(BOARD, WORKSPACE, "Compras",
        CodePrefix.standard(), BoardRules.none(), Optional.empty(),
        BoardLabels.none(), 8, 7,
        new Revision(5));
    Column column = new Column(TODO, BOARD, "A fazer", Position.first(),
        Optional.empty(), false, false, 1, Optional.of(Position.first()),
        SAVED);
    Change<Card> fresh = Card.create(COFFEE, BOARD, TODO, 7,
        Position.first(), "Comprar café", "", BY);
    return new Cards.NewCard(counted, column, fresh);
  }

  static Column column(ColumnId id, Position position, int occupancy,
      Optional<Position> cardsEnd) {
    return new Column(id, BOARD, "Coluna " + id.value(), position,
        Optional.empty(), false, false, occupancy, cardsEnd, SAVED);
  }

  static CardMove toDoing() {
    Column todo = column(TODO, Position.first(), 1,
        Optional.of(Position.first()));
    Column doing = column(DOING, Position.after(Position.first()).orElseThrow(),
        0, Optional.empty());
    return CardMove.of(coffee(), todo, Slot.atEnd(doing), BY);
  }

  static Card ordered(CardFieldValues values) {
    Card plain = coffee();
    return new Card(plain.id(), plain.board(), plain.column(), plain.number(),
        plain.position(), plain.title(), plain.description(),
        Optional.of(ORDER), values, List.of(), Optional.empty(),
        Checklist.none(), plain.assignee(), plain.parent(), plain.blockers(),
        plain.children(), plain.attachments(),
        plain.revision());
  }

  static Card parentOf(String id, ChildCounts children) {
    return new Card(new CardId(id), BOARD, TODO, 9, Position.first(),
        "Mudança", "", Optional.empty(), CardFieldValues.none(), List.of(),
        Optional.empty(), Checklist.none(), Optional.empty(), Optional.empty(),
        List.of(), children, 0, SAVED);
  }
}
