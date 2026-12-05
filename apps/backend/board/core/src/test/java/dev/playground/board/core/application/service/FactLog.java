package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.DomainFact;
import java.util.ArrayList;
import java.util.List;

/**
 * Os fatos e os contextos que as portas em memória receberam, na ordem das
 * gravações; uma mudança sem fatos quebra o contrato das portas.
 */
class FactLog {

  private final List<DomainFact> facts = new ArrayList<>();
  private final List<CommandContext> contexts = new ArrayList<>();

  void record(List<DomainFact> written, CommandContext context) {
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
