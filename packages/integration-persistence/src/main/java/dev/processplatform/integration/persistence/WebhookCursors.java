package dev.processplatform.integration.persistence;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import dev.processplatform.integration.core.IntegrationError;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O cursor da listagem de entregas: a chave da última linha lida, em texto
 * opaco para quem consome a API.
 */
final class WebhookCursors {

  private static final String SEPARATOR = "\n";
  private static final String INVALID = "O cursor da página é inválido.";

  private WebhookCursors() {
  }

  static String encode(Map<String, AttributeValue> lastKey) {
    String text = lastKey.get(IntegrationTable.PARTITION).s() + SEPARATOR
        + lastKey.get(IntegrationTable.SORT).s();
    return Base64.getUrlEncoder().withoutPadding()
        .encodeToString(text.getBytes(StandardCharsets.UTF_8));
  }

  /**
   * WHY: o cursor de outra inscrição é recusado aqui. Sem essa conferência, a
   * leitura começaria no meio de outra partição, e a resposta mostraria entregas
   * de um pedido que a pessoa não consultou.
   */
  static Map<String, AttributeValue> decode(String cursor, String partition) {
    return decode(cursor, partition, IntegrationTable.DELIVERY_PREFIX);
  }

  /**
   * Decodifica o cursor de uma partição, com o prefixo de ordenação que ela usa.
   */
  static Map<String, AttributeValue> decode(String cursor, String partition,
      String sortPrefix) {
    String[] parts = split(cursor);
    if (parts.length != 2 || !parts[0].equals(partition)
        || !parts[1].startsWith(sortPrefix)) {
      throw IntegrationError.invalidInput(INVALID);
    }
    return IntegrationTable.key(parts[0], parts[1]);
  }

  private static String[] split(String cursor) {
    try {
      return new String(Base64.getUrlDecoder().decode(cursor),
          StandardCharsets.UTF_8).split(SEPARATOR, -1);
    } catch (IllegalArgumentException malformed) {
      throw IntegrationError.invalidInput(INVALID);
    }
  }
}
