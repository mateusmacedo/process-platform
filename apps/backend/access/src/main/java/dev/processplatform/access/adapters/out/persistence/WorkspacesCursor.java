package dev.processplatform.access.adapters.out.persistence;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O cursor da lista de workspaces: a posição do último lido no índice, opaca
 * para quem chama.
 *
 * WHY: a consulta retoma por quatro atributos, mas três deles saem da
 * ordenação no índice ({@code NAME#<nome>#<id>}), que é o único texto do
 * cursor; um cursor que não se lê é entrada inválida, e não 500.
 */
final class WorkspacesCursor {

  private static final String PK = "pk";
  private static final String SK = "sk";
  private static final String GSI1PK = "gsi1pk";
  private static final String GSI1SK = "gsi1sk";
  private static final char SEPARATOR = '#';

  private WorkspacesCursor() {
  }

  static String encode(Map<String, AttributeValue> lastKey) {
    if (lastKey == null || lastKey.isEmpty()) {
      return null;
    }
    return Base64.getUrlEncoder().withoutPadding().encodeToString(
        lastKey.get(GSI1SK).s().getBytes(StandardCharsets.UTF_8));
  }

  static Map<String, AttributeValue> decode(String cursor) {
    if (cursor == null || cursor.isBlank()) {
      return null;
    }
    String byName = text(cursor);
    int idStart = byName.lastIndexOf(SEPARATOR) + 1;
    String id = byName.substring(idStart);
    boolean wellFormed = byName.startsWith(AccessTable.NAME_PREFIX)
        && idStart > AccessTable.NAME_PREFIX.length() + 1 && !id.isBlank();
    if (!wellFormed) {
      throw invalid();
    }
    String partition = AccessTable.workspace(new WorkspaceId(id));
    return Map.of(GSI1PK, AttributeValue.fromS(AccessTable.ALL_WORKSPACES),
        GSI1SK, AttributeValue.fromS(byName), PK,
        AttributeValue.fromS(partition), SK,
        AttributeValue.fromS(AccessTable.META));
  }

  private static String text(String cursor) {
    try {
      return new String(Base64.getUrlDecoder().decode(cursor),
          StandardCharsets.UTF_8);
    } catch (IllegalArgumentException notBase64) {
      throw invalid();
    }
  }

  private static AccessError invalid() {
    return AccessError.invalidInput("Cursor da lista de espaços inválido");
  }
}
