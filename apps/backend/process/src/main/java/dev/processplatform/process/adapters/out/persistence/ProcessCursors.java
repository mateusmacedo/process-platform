package dev.processplatform.process.adapters.out.persistence;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import dev.processplatform.process.core.ProcessError;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O cursor da lista de processos: a chave da última linha lida, em texto
 * opaco para quem consome a API.
 */
final class ProcessCursors {

  private static final String SEPARATOR = "\n";
  private static final int PARTS = 4;
  private static final String INVALID = "O cursor da página é inválido.";

  private ProcessCursors() {
  }

  static String encode(Map<String, AttributeValue> lastKey) {
    String text = String.join(SEPARATOR, lastKey.get("pk").s(),
        lastKey.get("sk").s(), lastKey.get("gsi1pk").s(),
        lastKey.get("gsi1sk").s());
    return Base64.getUrlEncoder().withoutPadding()
        .encodeToString(text.getBytes(StandardCharsets.UTF_8));
  }

  /**
   * WHY: o cursor de outra lista, de outro workspace, é recusado aqui; o
   * DynamoDB o recusaria só com um erro de validação.
   */
  static Map<String, AttributeValue> decode(String cursor, String listing) {
    String[] parts;
    try {
      parts = new String(Base64.getUrlDecoder().decode(cursor),
          StandardCharsets.UTF_8).split(SEPARATOR, -1);
    } catch (IllegalArgumentException malformed) {
      throw ProcessError.invalidInput(INVALID);
    }
    if (parts.length != PARTS || !parts[2].equals(listing)) {
      throw ProcessError.invalidInput(INVALID);
    }
    return Map.of("pk", Attributes.text(parts[0]), "sk",
        Attributes.text(parts[1]), "gsi1pk", Attributes.text(parts[2]),
        "gsi1sk", Attributes.text(parts[3]));
  }
}
