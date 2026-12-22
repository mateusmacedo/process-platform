package dev.processplatform.board.core.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * Os ids que o fato de uma mudança conhece, para quem lê o registro saber em
 * que tela ela aparece: o quadro, o cartão, a execução e a tarefa.
 */
public record ChangeScope(Optional<String> boardId, Optional<String> cardId,
    Optional<String> runId, Optional<String> taskId) {

  public ChangeScope {
    Objects.requireNonNull(boardId, "boardId");
    Objects.requireNonNull(cardId, "cardId");
    Objects.requireNonNull(runId, "runId");
    Objects.requireNonNull(taskId, "taskId");
  }
}
