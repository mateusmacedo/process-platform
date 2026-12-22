package dev.processplatform.integration.core.domain.model;

import java.util.regex.Pattern;

import dev.processplatform.integration.core.IntegrationError;

/**
 * A chave de idempotência do pedido (ADR 0032): de um a 128 caracteres
 * visíveis, sem espaço.
 */
public record IdempotencyKey(String value) {

  private static final Pattern FORMAT = Pattern.compile("[\\x21-\\x7E]{1,128}");

  public IdempotencyKey {
    if (value == null || !FORMAT.matcher(value).matches()) {
      throw IntegrationError.invalidInput(
          "A Idempotency-Key precisa ter de 1 a 128 caracteres visíveis.");
    }
  }
}
