package dev.processplatform.board.core.domain.model;

import dev.processplatform.board.core.BoardError;

/**
 * A chave que o cliente manda em {@code Idempotency-Key} para que a repetição
 * de um pedido não mude nada de novo (ADR 0032).
 */
public record IdempotencyKey(String value) {

  public static final int MAX_LENGTH = 128;
  private static final char FIRST_VISIBLE = '!';
  private static final char LAST_VISIBLE = '~';
  private static final String INVALID = "A chave de idempotência precisa ter"
      + " de 1 a " + MAX_LENGTH + " caracteres ASCII visíveis";

  public IdempotencyKey {
    if (value == null || value.isEmpty() || value.length() > MAX_LENGTH) {
      throw BoardError.invalidInput(INVALID);
    }
    for (int index = 0; index < value.length(); index++) {
      if (!isVisibleAscii(value.charAt(index))) {
        throw BoardError.invalidInput(INVALID);
      }
    }
  }

  private static boolean isVisibleAscii(char character) {
    return character >= FIRST_VISIBLE && character <= LAST_VISIBLE;
  }
}
