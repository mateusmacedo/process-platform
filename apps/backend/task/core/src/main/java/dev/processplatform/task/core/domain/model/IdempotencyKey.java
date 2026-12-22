package dev.processplatform.task.core.domain.model;

import dev.processplatform.task.core.TaskError;

/**
 * A chave que torna a repetição inofensiva (ADR 0032): a que o cliente manda
 * em {@code Idempotency-Key} ou o {@code eventId} da mensagem que causou a
 * mudança. Vira a causa dos fatos.
 */
public record IdempotencyKey(String value) {

  public static final int MAX_LENGTH = 128;
  private static final char FIRST_VISIBLE = '!';
  private static final char LAST_VISIBLE = '~';
  private static final String INVALID = "A chave de idempotência precisa ter"
      + " de 1 a " + MAX_LENGTH + " caracteres ASCII visíveis";

  public IdempotencyKey {
    if (value == null || value.isEmpty() || value.length() > MAX_LENGTH) {
      throw TaskError.invalidInput(INVALID);
    }
    for (int index = 0; index < value.length(); index++) {
      if (!isVisibleAscii(value.charAt(index))) {
        throw TaskError.invalidInput(INVALID);
      }
    }
  }

  private static boolean isVisibleAscii(char character) {
    return character >= FIRST_VISIBLE && character <= LAST_VISIBLE;
  }
}
