package dev.playground.process.core.domain.model;

import dev.playground.process.core.ProcessError;
import java.util.Objects;
import java.util.regex.Pattern;

/** A chave de idempotência que quem pede manda no cabeçalho (ADR 0032). */
public record IdempotencyKey(String value) {

  private static final Pattern FORMAT = Pattern.compile("[\\x21-\\x7E]{1,128}");

  public IdempotencyKey {
    Objects.requireNonNull(value, "value");
    if (!FORMAT.matcher(value).matches()) {
      throw ProcessError.invalidInput(
          "A chave de idempotência precisa ter de 1 a 128 caracteres visíveis.");
    }
  }
}
