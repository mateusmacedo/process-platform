package dev.processplatform.board.core.application.service;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.WorkspaceId;

/**
 * Os fatos e os contextos que as portas em memória receberam, na ordem das
 * gravações; uma mudança sem fatos quebra o contrato das portas.
 */
class FactLog implements WriteRecorder {

  private final List<DomainFact> facts = new ArrayList<>();
  private final List<CommandContext> contexts = new ArrayList<>();

  @Override
  public void commit(WorkspaceId workspace, CommandContext context,
      Effect effect, Object result, List<DomainFact> written) {
    if (written.isEmpty()) {
      throw new IllegalStateException("a porta recebeu uma mudança sem fatos");
    }
    facts.addAll(written);
    contexts.add(context);
  }

  List<DomainFact> facts() {
    return List.copyOf(facts);
  }

  List<CommandContext> contexts() {
    return List.copyOf(contexts);
  }
}
