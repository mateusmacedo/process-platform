package dev.processplatform.process.graph.domain.model;

/** As formas de repetir a tarefa humana e a aprovação, para os testes. */
public final class RepetitionGraphs {

  public static final String PARALLEL = "parallel";
  public static final String SEQUENTIAL = "sequential";

  private RepetitionGraphs() {
  }

  /** Uma instância por item da lista que a expressão devolve. */
  public static Repetition perItem(String mode, String expression) {
    return repetition(mode, "list", expression);
  }

  /** Tantas instâncias quantas a expressão diz. */
  public static Repetition times(String mode, String expression) {
    return repetition(mode, "count", expression);
  }

  /** Uma instância por candidato da tarefa. */
  public static Repetition perCandidate(String mode) {
    return repetition(mode, "candidates", null);
  }

  public static Repetition until(Repetition repetition, String condition) {
    return new Repetition(repetition.mode(), repetition.maxConcurrency(),
        repetition.source(), condition);
  }

  public static Repetition atMost(Repetition repetition, double open) {
    return new Repetition(repetition.mode(), open, repetition.source(),
        repetition.completionCondition());
  }

  public static Node repeated(Node node, Repetition repetition) {
    return node.with(NodeField.REPETITION, repetition);
  }

  private static Repetition repetition(String mode, String origin,
      String expression) {
    return new Repetition(mode, null, new Repetition.Source(origin, expression),
        null);
  }
}
