package dev.processplatform.board.persistence;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O cursor do histórico de um cartão: a chave do último registro lido, opaca
 * para quem chama, no mesmo formato do cursor dos comentários.
 *
 * <p>
 * WHY: a partição sai do workspace e do cartão do pedido, e só a chave de
 * ordenação vai no cursor; um cursor que não se lê é entrada inválida, e não
 * 500.
 */
final class ActivityCursor {

  private static final String PK = "pk";
  private static final String SK = "sk";

  private ActivityCursor() {
  }

  static String encode(Map<String, AttributeValue> lastKey) {
    if (lastKey == null || lastKey.isEmpty()) {
      return null;
    }
    return Base64.getUrlEncoder().withoutPadding().encodeToString(
        lastKey.get(SK).s().getBytes(StandardCharsets.UTF_8));
  }

  static Optional<Map<String, AttributeValue>> decode(WorkspaceId workspace,
      CardId card, String cursor) {
    if (cursor == null || cursor.isBlank()) {
      return Optional.empty();
    }
    String sort = text(cursor);
    if (!sort.startsWith(BoardTable.ACTIVITY_PREFIX)
        || sort.length() == BoardTable.ACTIVITY_PREFIX.length()) {
      throw invalid();
    }
    return Optional.of(Map.of(PK,
        AttributeValue.fromS(BoardTable.card(workspace, card)), SK,
        AttributeValue.fromS(sort)));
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
    return BoardError.invalidInput("Cursor do histórico do cartão inválido");
  }
}
