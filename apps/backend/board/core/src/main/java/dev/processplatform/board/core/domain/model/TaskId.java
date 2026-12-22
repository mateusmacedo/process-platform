package dev.processplatform.board.core.domain.model;

import dev.processplatform.board.core.BoardError;

/**
 * A tarefa humana do serviço {@code task}, no formato
 * {@code <runId>.<activationId>} que o {@code run} dá a ela; o {@code board}
 * só a guarda e a repassa, sem montar nem desmontar o valor.
 */
public record TaskId(String value) {

  public static final int MAX_LENGTH = 200;
  private static final char FIRST_VISIBLE = '!';
  private static final char LAST_VISIBLE = '~';
  private static final String INVALID = "O id da tarefa precisa ter de 1 a "
      + MAX_LENGTH + " caracteres ASCII visíveis";

  public TaskId {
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
