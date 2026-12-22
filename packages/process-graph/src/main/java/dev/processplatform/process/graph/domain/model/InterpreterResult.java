package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * O que o interpretador devolve: o estado seguinte com os efeitos do passo,
 * na ordem em que aconteceram, ou a recusa, com o estado recebido intacto.
 */
public sealed interface InterpreterResult {

  record Accepted(RunState state, List<RunEffect> effects)
      implements
        InterpreterResult {

    public Accepted {
      Objects.requireNonNull(state, "state");
      effects = List.copyOf(effects);
    }
  }

  record Refused(RunRefusal refusal) implements InterpreterResult {

    public Refused {
      Objects.requireNonNull(refusal, "refusal");
    }
  }
}
