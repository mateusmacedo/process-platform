package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.DomainFact;
import dev.playground.board.core.domain.model.WorkspaceId;
import java.util.List;

/**
 * O que as portas em memória registram a cada gravação, como a transação do
 * adaptador grava o recibo do comando e os fatos junto da mudança.
 */
public interface WriteRecorder {

  /** O efeito da gravação, como o recibo do comando o guarda. */
  enum Effect {
    CREATED,
    CHANGED,
    DELETED
  }

  void commit(WorkspaceId workspace, CommandContext context, Effect effect,
      Object result, List<DomainFact> facts);
}
