package dev.playground.board.persistence;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.CardTypeId;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WorkspaceId;
import java.util.Map;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.model.Update;

/**
 * As ações das transações que gravam cartões: cada item inteiro sobre a
 * revisão lida, o índice dos filhos na partição do pai ({@link ChildItem}), a
 * numeração do quadro e a contagem de cartões do tipo.
 */
final class CardActions {

  static final TableSchema<CardItem> CARD_SCHEMA = TableSchema
      .fromBean(CardItem.class);
  private static final TableSchema<ColumnItem> COLUMN_SCHEMA = TableSchema
      .fromBean(ColumnItem.class);
  static final TableSchema<ChildItem> CHILD_SCHEMA = TableSchema
      .fromBean(ChildItem.class);

  private final String table;

  CardActions(String table) {
    this.table = table;
  }

  /** O item do cartão com a revisão que a gravação deixa. */
  static Map<String, AttributeValue> image(WorkspaceId workspace, Card card,
      Revision stored) {
    return CARD_SCHEMA.itemToMap(CardItem.of(workspace, card, stored), true);
  }

  /** O cartão novo, que ainda não pode existir. */
  TransactWriteItem fresh(Map<String, AttributeValue> image) {
    return BoardTable.put(table, image, BoardTable.ABSENT);
  }

  /** O item do cartão sobre a revisão que {@code read} leu. */
  TransactWriteItem over(Map<String, AttributeValue> image, Card read) {
    return BoardTable.put(table, image,
        BoardTable.revisionIs(read.revision().value()));
  }

  /** O cartão inteiro com a revisão seguinte, sobre a revisão lida. */
  TransactWriteItem overRevision(WorkspaceId workspace, Card card) {
    return over(image(workspace, card, card.revision().next()), card);
  }

  /** A coluna inteira com a revisão seguinte, sobre a revisão lida. */
  TransactWriteItem columnOverRevision(WorkspaceId workspace, Column column) {
    return BoardTable.put(table,
        COLUMN_SCHEMA.itemToMap(
            ColumnItem.of(workspace, column, column.revision().next()), true),
        BoardTable.revisionIs(column.revision().value()));
  }

  /** O cartão conferido na revisão lida, sem gravação. */
  TransactWriteItem unchanged(WorkspaceId workspace, Card card) {
    return BoardTable.check(table,
        BoardTable.keyOf(BoardTable.card(workspace, card.id()),
            BoardTable.CARD_SORT_KEY),
        BoardTable.revisionIs(card.revision().value()));
  }

  TransactWriteItem childLink(WorkspaceId workspace, CardId parent,
      CardId child) {
    return BoardTable.put(table, CHILD_SCHEMA
        .itemToMap(ChildItem.of(workspace, parent, child), true), null);
  }

  TransactWriteItem childUnlink(WorkspaceId workspace, CardId parent,
      CardId child) {
    return BoardTable.delete(table, BoardTable
        .keyOf(BoardTable.card(workspace, parent), BoardTable.child(child)),
        null);
  }

  /**
   * O quadro com o número seguinte, na condição de que o gravado ainda seja o
   * do primeiro cartão, e {@code count} cartões a mais, sem tocar na revisão
   * nem na configuração dele.
   */
  TransactWriteItem numbering(Board counted, long firstNumber, int count) {
    return TransactWriteItem.builder().update(Update.builder()
        .tableName(table)
        .key(Map.of("pk",
            AttributeValue
                .fromS(BoardTable.board(counted.workspace(), counted.id())),
            "sk", AttributeValue.fromS(BoardTable.BOARD_SORT_KEY)))
        .updateExpression("SET #nextNumber = :next ADD #cardCount :count")
        .conditionExpression("#nextNumber = :number")
        .expressionAttributeNames(
            Map.of("#nextNumber", "nextNumber", "#cardCount", "cardCount"))
        .expressionAttributeValues(Map.of(":next",
            AttributeValue.fromN(Long.toString(counted.nextNumber())),
            ":count", AttributeValue.fromN(Integer.toString(count)), ":number",
            AttributeValue.fromN(Long.toString(firstNumber))))
        .build()).build();
  }

  /**
   * Soma {@code delta} à contagem de cartões do tipo, sem trocar a revisão
   * dele; o tipo precisa existir, para a soma não criar um item solto.
   */
  TransactWriteItem usage(WorkspaceId workspace, BoardId board,
      CardTypeId type, int delta) {
    return TransactWriteItem.builder().update(Update.builder()
        .tableName(table)
        .key(BoardTable.keyOf(BoardTable.board(workspace, board),
            BoardTable.cardType(type)))
        .updateExpression("ADD #usage :delta")
        .conditionExpression("attribute_exists(pk)")
        .expressionAttributeNames(Map.of("#usage", "usage"))
        .expressionAttributeValues(
            Map.of(":delta", AttributeValue.fromN(Integer.toString(delta))))
        .build()).build();
  }

  /**
   * A recusa por revisão quando uma das primeiras {@code written} ações caiu
   * na condição; outro motivo de cancelamento segue como veio.
   */
  static Throwable refusedAmong(TransactionCanceledException canceled,
      int written, String message) {
    for (int action = 0; action < written; action++) {
      if (BoardTable.refusedAt(canceled, action)) {
        return BoardError.preconditionFailed(message);
      }
    }
    return canceled;
  }

  static Card revised(Card card, Revision stored) {
    return new Card(card.id(), card.board(), card.column(), card.number(),
        card.position(), card.title(), card.description(), card.type(),
        card.fields(), card.labels(), card.due(), card.checklist(),
        card.assignee(), card.parent(), card.blockers(), card.relations(),
        card.children(), card.attachments(), card.archival(), stored,
        card.legacy());
  }
}
