package dev.processplatform.board.persistence;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O cursor da lista de quadros: a posição do último lido no índice, opaca
 * para quem chama.
 *
 * WHY: a consulta retoma por quatro atributos, mas três deles saem do
 * workspace do pedido e da ordenação no índice ({@code NAME#<nome>#<id>}), que
 * é o único texto do cursor; um cursor que não se lê é entrada inválida, e não
 * 500.
 */
final class BoardsCursor {

  private static final String PK = "pk";
  private static final String SK = "sk";
  private static final String GSI2PK = "gsi2pk";
  private static final String GSI2SK = "gsi2sk";
  private static final char SEPARATOR = '#';

  private BoardsCursor() {
  }

  static String encode(Map<String, AttributeValue> lastKey) {
    if (lastKey == null || lastKey.isEmpty()) {
      return null;
    }
    return Base64.getUrlEncoder().withoutPadding().encodeToString(
        lastKey.get(GSI2SK).s().getBytes(StandardCharsets.UTF_8));
  }

  static Optional<Map<String, AttributeValue>> decode(WorkspaceId workspace,
      String cursor) {
    if (cursor == null || cursor.isBlank()) {
      return Optional.empty();
    }
    String byName = text(cursor);
    int idStart = byName.lastIndexOf(SEPARATOR) + 1;
    String id = byName.substring(idStart);
    boolean wellFormed = byName.startsWith(BoardTable.NAME_PREFIX)
        && idStart > BoardTable.NAME_PREFIX.length() + 1 && !id.isBlank();
    if (!wellFormed) {
      throw invalid();
    }
    String partition = BoardTable.board(workspace, new BoardId(id));
    return Optional.of(Map.of(GSI2PK,
        AttributeValue.fromS(BoardTable.boards(workspace)), GSI2SK,
        AttributeValue.fromS(byName), PK, AttributeValue.fromS(partition), SK,
        AttributeValue.fromS(BoardTable.BOARD_SORT_KEY)));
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
    return BoardError.invalidInput("Cursor da lista de quadros inválido");
  }
}
