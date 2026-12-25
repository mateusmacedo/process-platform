package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * A definição de tempo de uma borda como o desenho a traz: a data, a duração ou
 * o ciclo, em ISO 8601 ou na expressão que o calcula. O tempo só é conhecido
 * quando a atividade começa e o relógio arma ({@link RunTimer}).
 *
 * <p>
 * NOTE: no rascunho os três podem faltar; a publicação recusa.
 */
public record BoundaryClock(String definitionId, String timeDate,
    String timeDuration, String timeCycle) {

  public BoundaryClock {
    Objects.requireNonNull(definitionId, "definitionId");
  }

  /** A definição que não se repete. */
  public BoundaryClock(String definitionId, String timeDate,
      String timeDuration) {
    this(definitionId, timeDate, timeDuration, null);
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
            RunStep.filled(timer.timeDuration()),
            RunStep.filled(timer.timeCycle()));
      }
    }
    return null;
  }
}
