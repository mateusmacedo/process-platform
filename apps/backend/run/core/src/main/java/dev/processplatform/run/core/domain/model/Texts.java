package dev.processplatform.run.core.domain.model;

import java.util.Objects;
import java.util.Optional;

/** Conferência comum dos identificadores e dos textos que o núcleo recebe. */
final class Texts {

  private Texts() {
  }

  static String require(String value, String what) {
    Objects.requireNonNull(value, what);
    if (value.isBlank()) {
      throw new IllegalArgumentException(what + " não pode ser vazio");
    }
    return value;
  }

  /** O texto opcional, com o texto em branco valendo como ausente. */
  static Optional<String> optional(Optional<String> value) {
    Objects.requireNonNull(value, "value");
    return value.filter(text -> !text.isBlank());
  }

  static int requirePositive(int value, String what) {
    if (value < 1) {
      throw new IllegalArgumentException(what + " precisa ser positivo: "
          + value);
    }
    return value;
  }
}
