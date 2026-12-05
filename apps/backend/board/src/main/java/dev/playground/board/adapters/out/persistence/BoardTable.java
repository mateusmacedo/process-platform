package dev.playground.board.adapters.out.persistence;

import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.Position;
import dev.playground.board.core.domain.model.WorkspaceId;
import java.util.List;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: uma tabela só, com toda chave começando pelo workspace (ADR 0033). O
 * quadro fica em {@code WS#<ws>#BOARD#<id>} / {@code BOARD}, na partição que
 * também guarda as colunas ({@code COLUMN#<id>}) e os tipos de cartão. O nome reservado fica em
 * {@code WS#<ws>#BOARDNAME#<nome comparável>} / {@code NAME}, gravado na mesma
 * transação que o quadro, para dois quadros nunca terem o mesmo nome. O índice
 * {@code gsi2} lista os quadros do workspace, sob {@code WS#<ws>#BOARDS} e
 * ordenados por {@code NAME#<nome comparável>#<id>}. O cartão tem a partição
 * dele, {@code WS#<ws>#CARD#<id>} / {@code CARD}, e o índice {@code gsi1} lista
 * os cartões de uma coluna, sob {@code WS#<ws>#BOARD#<id>#COLUMN#<id>} e
 * ordenados por {@code <posição>#<id>}.
 */
final class BoardTable {

  static final String BY_NAME_INDEX = "gsi2";
  static final String BY_COLUMN_INDEX = "gsi1";
  static final String BOARD = "BOARD";
  static final String NAME = "NAME";
  static final String NAME_PREFIX = "NAME#";
  static final String COLUMN_PREFIX = "COLUMN#";
  static final String CARD = "CARD";
  static final Expression ABSENT = Expression.builder()
      .expression("attribute_not_exists(pk)").build();
  private static final String CONDITION_FAILED = "ConditionalCheckFailed";

  private BoardTable() {
  }

  static String board(WorkspaceId workspace, BoardId id) {
    return "WS#" + workspace.value() + "#BOARD#" + id.value();
  }

  static String boardName(WorkspaceId workspace, String nameKey) {
    return "WS#" + workspace.value() + "#BOARDNAME#" + nameKey;
  }

  static String column(ColumnId id) {
    return COLUMN_PREFIX + id.value();
  }

  static String card(WorkspaceId workspace, CardId id) {
    return "WS#" + workspace.value() + "#CARD#" + id.value();
  }

  static String cardsOf(WorkspaceId workspace, BoardId board,
      ColumnId column) {
    return board(workspace, board) + "#" + column(column);
  }

  /**
   * WHY: a posição ordena como texto; o id no fim desempata e deixa a chave
   * única no índice.
   */
  static String cardInColumn(Position position, CardId id) {
    return position.value() + "#" + id.value();
  }

  static String boards(WorkspaceId workspace) {
    return "WS#" + workspace.value() + "#BOARDS";
  }

  /**
   * WHY: a ordenação do índice é a da chave; com o nome comparável, a lista
   * sai por nome sem contar maiúsculas e acentos, e o id no fim desempata.
   */
  static String boardByName(String nameKey, BoardId id) {
    return NAME_PREFIX + nameKey + "#" + id.value();
  }

  static Key key(String partition, String sort) {
    return Key.builder().partitionValue(partition).sortValue(sort).build();
  }

  static Key partition(String partition) {
    return Key.builder().partitionValue(partition).build();
  }

  static Expression revisionIs(long revision) {
    return Expression.builder().expression("#revision = :revision")
        .putExpressionName("#revision", "revision")
        .putExpressionValue(":revision",
            AttributeValue.fromN(Long.toString(revision)))
        .build();
  }

  static Expression unchangedAndEmpty(long revision) {
    return Expression.builder()
        .expression("#revision = :revision AND #cardCount = :none")
        .putExpressionName("#revision", "revision")
        .putExpressionName("#cardCount", "cardCount")
        .putExpressionValue(":revision",
            AttributeValue.fromN(Long.toString(revision)))
        .putExpressionValue(":none", AttributeValue.fromN("0"))
        .build();
  }

  static Expression unchangedAndUnoccupied(long revision) {
    return Expression.builder()
        .expression("#revision = :revision AND #occupancy = :none")
        .putExpressionName("#revision", "revision")
        .putExpressionName("#occupancy", "occupancy")
        .putExpressionValue(":revision",
            AttributeValue.fromN(Long.toString(revision)))
        .putExpressionValue(":none", AttributeValue.fromN("0"))
        .build();
  }

  /** Se a condição da ação {@code index} da transação foi a que falhou. */
  static boolean refusedAt(TransactionCanceledException canceled, int index) {
    List<CancellationReason> reasons = canceled.cancellationReasons();
    return index < reasons.size()
        && CONDITION_FAILED.equals(reasons.get(index).code());
  }
}
