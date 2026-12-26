package dev.processplatform.process.graph.domain.model;

/**
 * O que a definição de evento de um nó do próprio fluxo faz, além de lançar e
 * de capturar: {@code clock} é o tempo que o temporizador e a espera por evento
 * aguardam ou que dispara o Início, e falta ({@code null}) no nó sem um;
 * {@code terminates} diz que o fim é de término.
 */
public record FlowEvent(BoundaryClock clock, boolean terminates) {

  /** O nó que não espera um tempo nem termina o nível. */
  public static final FlowEvent NONE = new FlowEvent(null, false);

  static FlowEvent of(Node node, Declarations declarations,
      Semantics semantics) {
    return switch (node.kind()) {
      case START, TIMER, WAIT_EVENT -> semantics.runsTimerEvents()
          ? new FlowEvent(BoundaryClock.written(node, declarations), false)
          : NONE;
      case END -> semantics.runsTerminateEvents()
          ? new FlowEvent(null, terminates(node, declarations))
          : NONE;
      default -> NONE;
    };
  }

  /** O nó espera o tempo da definição dele. */
  boolean timed() {
    return clock != null;
  }

  private static boolean terminates(Node end, Declarations declarations) {
    return EventDefinitions.of(end, declarations).stream().anyMatch(
        definition -> definition.type() == EventDefinition.Type.TERMINATE);
  }
}
