package dev.processplatform.run.adapters.in.rest;

import java.util.Optional;

/**
 * O parâmetro de consulta vazio vale como ausente: a URL montada com o campo
 * em branco ({@code ?state=&cursor=}) lê a primeira página de tudo.
 */
final class Queries {

  private Queries() {
  }

  static Optional<String> given(String value) {
    if (value == null || value.isBlank()) {
      return Optional.empty();
    }
    return Optional.of(value);
  }
}
