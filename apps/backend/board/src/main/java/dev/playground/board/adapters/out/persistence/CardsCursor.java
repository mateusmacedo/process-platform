package dev.playground.board.adapters.out.persistence;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.WorkspaceId;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O cursor da lista de cartões de uma coluna: a posição do último lido no
 * índice, opaca para quem chama.
 *
 * WHY: a consulta retoma por quatro atributos, mas três deles saem do pedido
 * (workspace, quadro e coluna) e da ordenação no índice
 * ({@code <posição>#<id>}), que é o único texto do cursor; um cursor que não
 * se lê é entrada inválida, e não 500.
 */
final class CardsCursor {

  private static final String PK = "pk";
  private static final String SK = "sk";
  private static final String GSI1PK = "gsi1pk";
  private static final String GSI1SK = "gsi1sk";
  private static final char SEPARATOR = '#';

  private CardsCursor() {
  }

  static String encode(Map<String, AttributeValue> lastKey) {
    if (lastKey == null || lastKey.isEmpty()) {
      return null;
    }
    return Base64.getUrlEncoder().withoutPadding().encodeToString(
        lastKey.get(GSI1SK).s().getBytes(StandardCharsets.UTF_8));
  }

  static Map<String, AttributeValue> decode(WorkspaceId workspace,
      BoardId board, ColumnId column, String cursor) {
    if (cursor == null || cursor.isBlank()) {
      return null;
    }
    String inColumn = text(cursor);
    int idStart = inColumn.lastIndexOf(SEPARATOR) + 1;
    String id = inColumn.substring(idStart);
    boolean wellFormed = idStart > 1 && !id.isBlank();
    if (!wellFormed) {
      throw invalid();
    }
    return Map.of(GSI1PK,
        AttributeValue.fromS(BoardTable.cardsOf(workspace, board, column)),
        GSI1SK, AttributeValue.fromS(inColumn), PK,
        AttributeValue.fromS(BoardTable.card(workspace, new CardId(id))), SK,
        AttributeValue.fromS(BoardTable.CARD));
  }

  private static String text(String cursor) {
    try {
      return new String(Base64.getUrlDecoder().decode(cursor),
          StandardCharsets.UTF_8);
    } catch (IllegalArgumentException notBase64) {
      throw invalid();
    }
  }

  private static BoardError invalid() {
    return BoardError.invalidInput("Cursor da lista de cartões inválido");
  }
}
