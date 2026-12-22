package dev.processplatform.board.core.application.service;

import java.util.List;

import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.WorkspaceId;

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
