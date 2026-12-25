package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;

import java.util.List;
import java.util.stream.Stream;

/**
 * As bordas de tempo dos testes (semântica 5) e a atividade "t" de cada tipo. A
 * definição de cada borda tem o id {@code def-<borda>}, e o desenho é o de
 * {@link MessageGraphs#guarded}, em que cada borda leva à tarefa
 * {@code r-<borda>}.
 */
public final class BoundaryGraphs {

  /** A lista que o "para cada" percorre, como as expressões a conhecem. */
  public static final String ITEMS = "lista";

  /** A última semântica em que a borda de tempo não disparava sozinha. */
  public static final Semantics WITHOUT_CLOCKS = new Semantics(4);

  private BoundaryGraphs() {
  }

  /** A borda que vence depois da duração. */
  public static Node after(String id, String parentId, String duration) {
    return defining(RunGraphs.exception(id, parentId),
        EventDefinition.TimerDefinition.after("def-" + id, duration));
  }

  /** A borda que vence na data. */
  public static Node at(String id, String parentId, String date) {
    return defining(RunGraphs.exception(id, parentId),
        EventDefinition.TimerDefinition.at("def-" + id, date));
  }

  /** A borda que vence a cada ocorrência do ciclo. */
  public static Node every(String id, String parentId, String cycle) {
    return defining(RunGraphs.exception(id, parentId),
        EventDefinition.TimerDefinition.every("def-" + id, cycle));
  }

  public static Node defining(Node boundary, EventDefinition... definitions) {
    return boundary.with(NodeField.EVENT_DEFINITIONS, List.of(definitions));
  }

  /** O vencimento da borda na etapa. */
  public static RunEvent due(String step, String boundary) {
    return new RunEvent.DeadlineReached(step, null, boundary);
  }

  public static RunDriver startedWithoutClocks(Graph graph) {
    return startedWithoutClocks(graph, new ScriptedExpressions());
  }

  public static RunDriver startedWithoutClocks(Graph graph,
      ScriptedExpressions expressions) {
    return RunDriver.started(
        RunLevel.of(graph, PublishedGraphs.none(), WITHOUT_CLOCKS),
        expressions);
  }

  /** O "para cada" de {@link #ITEMS}, com até {@code limit} itens abertos. */
  public static Node forEach(String id, int limit) {
    return node(id, NodeKind.FOR_EACH).with(NodeField.SOURCE, ITEMS)
        .with(NodeField.MAX_CONCURRENCY, (double) limit);
  }

  public static ScriptedExpressions listing(String... items) {
    return new ScriptedExpressions().returning(ITEMS, List.of(items));
  }

  /** Uma atividade "t" de cada tipo, com o que ela precisa para esperar. */
  public static Stream<Node> activities() {
    return Stream.of(task("t"), node("t", NodeKind.HUMAN_TASK),
        node("t", NodeKind.APPROVAL), node("t", NodeKind.AUTOMATED_TASK),
        node("t", NodeKind.SEND_MESSAGE),
        MessageGraphs.receiving("t", "pedido"), forEach("t", 1),
        RunGraphs.subprocess("t", around(task("inner"))));
  }
}
