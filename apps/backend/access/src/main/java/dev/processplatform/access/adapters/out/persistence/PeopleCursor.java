package dev.processplatform.access.adapters.out.persistence;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import dev.processplatform.access.core.AccessError;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O cursor da busca de pessoas: a chave do último item lido na varredura,
 * opaca para quem chama.
 *
 * WHY: a chave volta ao cliente e de lá para cá; só a partição e a ordenação
 * vão no texto, e um cursor que não se lê é entrada inválida, e não 500.
 */
final class PeopleCursor {

  private static final String SEPARATOR = "\n";
  private static final String PK = "pk";
  private static final String SK = "sk";

  private PeopleCursor() {
  }

  static String encode(Map<String, AttributeValue> lastKey) {
    if (lastKey == null || lastKey.isEmpty()) {
      return null;
    }
    String text = lastKey.get(PK).s() + SEPARATOR + lastKey.get(SK).s();
    return Base64.getUrlEncoder().withoutPadding()
        .encodeToString(text.getBytes(StandardCharsets.UTF_8));
  }

  static Map<String, AttributeValue> decode(String cursor) {
    if (cursor == null || cursor.isBlank()) {
      return null;
    }
    String[] parts = text(cursor).split(SEPARATOR, -1);
    if (parts.length != 2 || parts[0].isEmpty() || parts[1].isEmpty()) {
      throw invalid();
    }
    return Map.of(PK, AttributeValue.fromS(parts[0]), SK,
        AttributeValue.fromS(parts[1]));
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
    return AccessError.invalidInput("Cursor da busca inválido");
  }
}
