package dev.processplatform.integration.core.domain.model;

import dev.processplatform.integration.core.IntegrationError;

/**
 * WHY: o id entra nas chaves da tabela, que são compostas com {@code #}; um id
 * com esse separador, ou com espaço, quebraria a leitura por partição.
 */
final class Identifier {

  private static final int MAX_LENGTH = 128;

  private Identifier() {
  }

  static String of(String value, String what) {
    if (value == null || value.isBlank()) {
      throw IntegrationError.invalidInput("Informe " + what + ".");
    }
    if (value.length() > MAX_LENGTH || hasForbiddenCharacter(value)) {
      throw IntegrationError.invalidInput(
          "O identificador de " + what + " é inválido.");
    }
    return value;
  }

  private static boolean hasForbiddenCharacter(String value) {
    return value.chars().anyMatch(
        character -> character == '#' || Character.isWhitespace(character)
            || Character.isISOControl(character));
  }
}
