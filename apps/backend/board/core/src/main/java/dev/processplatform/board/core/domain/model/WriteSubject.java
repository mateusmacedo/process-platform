package dev.processplatform.board.core.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * O que uma gravação muda, para contar a disputa dela ({@link WriteDispute}):
 * o cartão, o quadro (com as colunas, os tipos e os vínculos dele) ou a tarefa
 * delegada, e a operação que pediu a gravação, quando quem grava a conhece.
 */
public record WriteSubject(WorkspaceId workspace, Kind kind, String id,
    Optional<String> correlationId) {

  /** O tipo do recurso que o {@code id} aponta. */
  public enum Kind {
    BOARD,
    CARD,
    TASK
  }

  public WriteSubject {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(correlationId, "correlationId");
  }

  public static WriteSubject ofBoard(WorkspaceId workspace, BoardId board) {
    return new WriteSubject(workspace, Kind.BOARD, board.value(),
        Optional.empty());
  }

  public static WriteSubject ofCard(WorkspaceId workspace, CardId card) {
    return new WriteSubject(workspace, Kind.CARD, card.value(),
        Optional.empty());
  }

  public static WriteSubject ofTask(WorkspaceId workspace, TaskId task) {
    return new WriteSubject(workspace, Kind.TASK, task.value(),
        Optional.empty());
  }

  /** A mesma gravação, com a operação do pedido que a causou. */
  public WriteSubject within(CommandContext context) {
    return new WriteSubject(workspace, kind, id,
        Optional.of(context.correlationId()));
  }
}
