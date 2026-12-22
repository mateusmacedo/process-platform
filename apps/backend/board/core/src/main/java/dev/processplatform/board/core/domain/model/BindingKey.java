package dev.processplatform.board.core.domain.model;

import dev.processplatform.board.core.BoardError;

/**
 * A chave do vínculo entre coluna e processo no quadro, escolhida por quem o
 * configura e estável entre as versões dele, como {@code contract-review}:
 * letras minúsculas sem acento e números, com hífens só entre eles, até
 * {@value #MAX_LENGTH} caracteres.
 */
public record BindingKey(String value) {

  public static final int MAX_LENGTH = 64;
  private static final char SEPARATOR = '-';
  private static final String INVALID = "A chave do vínculo tem de 1 a "
      + MAX_LENGTH + " caracteres: letras minúsculas sem acento e números,"
      + " com hífens só entre eles";

  public BindingKey {
    if (value == null || value.isEmpty() || value.length() > MAX_LENGTH
        || !wellFormed(value)) {
      throw BoardError.invalidInput(INVALID);
    }
  }

  private static boolean wellFormed(String value) {
    boolean afterSeparator = true;
    for (int index = 0; index < value.length(); index++) {
      char character = value.charAt(index);
      boolean separator = character == SEPARATOR;
      if (separator && afterSeparator) {
        return false;
      }
      if (!separator && !isLowerAlphanumeric(character)) {
        return false;
      }
      afterSeparator = separator;
    }
    return !afterSeparator;
  }

  private static boolean isLowerAlphanumeric(char character) {
    return (character >= 'a' && character <= 'z')
        || (character >= '0' && character <= '9');
  }
}
