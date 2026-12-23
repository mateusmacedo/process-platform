package dev.processplatform.task.core.domain.model;

import dev.processplatform.task.core.TaskError;

/** O limite do valor que vai à API (ADR 0054). */
final class CheckedValue {

  static final int MAX_LENGTH = 200;

  private CheckedValue() {
  }

  /**
   * INVARIANT: o valor acima do limite é recusado aqui, e nunca vira "sem
   * resposta"; a contagem é por caractere, como a de quem chama a API.
   */
  static void require(String value, String label) {
    if (value.codePointCount(0, value.length()) > MAX_LENGTH) {
      throw TaskError.invalidInput("O campo " + label + " aceita até "
          + MAX_LENGTH + " caracteres.");
    }
  }
}
