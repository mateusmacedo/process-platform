package dev.processplatform.integration.core.domain.model;

import java.util.regex.Pattern;

import dev.processplatform.integration.core.IntegrationError;

/**
 * A chave que o remetente dá à própria mensagem (o {@code Idempotency-Key} da
 * entrada): de um a 63 caracteres visíveis, sem espaço.
 *
 * <p>
 * WHY: o limite é o menor dos esquemas de entrada. O
 * {@code card.create-requested.v1} aceita até 90 caracteres e o
 * {@code run.external-signal-requested.v1}, 63; a mesma chave tem de valer nos
 * dois.
 */
public record SenderKey(String value) {

  public static final int MAX_LENGTH = 63;

  private static final Pattern FORMAT = Pattern.compile(
      "[!-~]{1," + MAX_LENGTH + "}");

  public SenderKey {
    if (value == null || !FORMAT.matcher(value).matches()) {
      throw IntegrationError.invalidInput(
          "A Idempotency-Key precisa ter de 1 a 63 caracteres visíveis, sem espaço.");
    }
  }
}
