package dev.processplatform.idempotency;

/** NOTE: de 1 a 128 caracteres ASCII visíveis, escolhidos por quem pede. */
public record IdempotencyKey(String value) {

  private static final int MAX_LENGTH = 128;
  private static final char FIRST_VISIBLE = '!';
  private static final char LAST_VISIBLE = '~';

  public IdempotencyKey {
    if (!isValid(value)) {
      throw new IdempotencyRefusal(IdempotencyRefusal.Code.INVALID_KEY,
          "O cabeçalho Idempotency-Key deve ter de 1 a " + MAX_LENGTH
              + " caracteres ASCII visíveis");
    }
  }

  private static boolean isValid(String value) {
    if (value == null || value.isEmpty() || value.length() > MAX_LENGTH) {
      return false;
    }
    for (int index = 0; index < value.length(); index++) {
      char character = value.charAt(index);
      if (character < FIRST_VISIBLE || character > LAST_VISIBLE) {
        return false;
      }
    }
    return true;
  }
}
