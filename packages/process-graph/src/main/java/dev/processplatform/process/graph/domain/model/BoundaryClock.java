package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * Uma definição de tempo como o desenho a traz: a data, a duração ou o ciclo,
 * em ISO 8601 ou na expressão que o calcula. O tempo só é conhecido quando o
 * relógio arma ({@link RunTimer}): na borda, quando a atividade começa; no meio
 * do fluxo ({@link FlowEvent}), quando a ficha chega ao nó.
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
    return semantics.boundaryTimersFire()
        ? written(exception, declarations)
        : null;
  }

  /** A primeira definição de tempo do nó, ou {@code null} sem uma. */
  static BoundaryClock written(Node node, Declarations declarations) {
    for (EventDefinition definition : EventDefinitions.of(node,
        declarations)) {
      if (definition instanceof EventDefinition.TimerDefinition timer) {
        return of(timer);
      }
    }
    return null;
  }

  static BoundaryClock of(EventDefinition.TimerDefinition timer) {
    return new BoundaryClock(timer.id(), RunStep.filled(timer.timeDate()),
        RunStep.filled(timer.timeDuration()),
        RunStep.filled(timer.timeCycle()));
  }
}
