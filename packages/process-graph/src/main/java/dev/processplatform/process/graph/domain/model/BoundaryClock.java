package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * A definição de tempo de uma borda como o desenho a traz: a data ou a duração,
 * em ISO 8601 ou na expressão que a calcula. O tempo só é conhecido quando a
 * atividade começa e o relógio arma ({@link RunTimer}).
 *
 * <p>
 * NOTE: no rascunho os dois podem faltar; a publicação recusa.
 */
public record BoundaryClock(String definitionId, String timeDate,
    String timeDuration) {

  public BoundaryClock {
    Objects.requireNonNull(definitionId, "definitionId");
  }

  /**
   * A definição de tempo da borda, ou {@code null} quando ela não tem uma ou a
   * semântica ainda não a dispara.
   */
  static BoundaryClock of(Node exception, Declarations declarations,
      Semantics semantics) {
    if (!semantics.boundaryTimersFire()) {
      return null;
    }
    for (EventDefinition definition : EventDefinitions.of(exception,
        declarations)) {
      if (definition instanceof EventDefinition.TimerDefinition timer) {
        return new BoundaryClock(timer.id(), RunStep.filled(timer.timeDate()),
            RunStep.filled(timer.timeDuration()));
      }
    }
    return null;
  }
}
