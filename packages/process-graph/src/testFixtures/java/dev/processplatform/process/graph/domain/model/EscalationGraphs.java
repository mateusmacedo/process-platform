package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Os desenhos com escalação dos testes do interpretador e da suíte. */
public final class EscalationGraphs {

  public static final String LATE_CODE = "LATE";
  public static final String LIMIT_CODE = "OVER_LIMIT";

  private EscalationGraphs() {
  }

  /** As escalações e os erros que os desenhos referem. */
  public static Declarations declarations() {
    ItemDeclaration notice = new ItemDeclaration("aviso",
        ItemDeclaration.Kind.INFORMATION, false,
        new ItemDeclaration.Structure(List.of(
            ActivityField.of("motivo", "Motivo", ActivityField.Type.TEXT,
                true),
            ActivityField.of("valor", "Valor", ActivityField.Type.NUMBER,
                false))),
        List.of(), Map.of());
    Declarations errors = ErrorGraphs.declarations();
    List<ItemDeclaration> items = new ArrayList<>(errors.itemDefinitions());
    items.add(notice);
    return new Declarations(items, errors.errors(), List.of(),
        List.of(escalation("atraso", "Atraso", LATE_CODE, "aviso"),
            escalation("limite", "AcimaDoLimite", LIMIT_CODE, null)));
  }

  public static EscalationDeclaration escalation(String id, String name,
      String code, String structureRef) {
    return new EscalationDeclaration(id, name, code, structureRef, List.of(),
        Map.of());
  }

  /** O fim ou o evento intermediário que lança as escalações, na ordem. */
  public static Node throwing(String id, NodeKind kind,
      String... escalationIds) {
    return defining(node(id, kind), escalationIds);
  }

  public static Node catching(String id, String parentId,
      String escalationId) {
    return defining(RunGraphs.exception(id, parentId), escalationId);
  }

  public static Node nonInterrupting(Node boundary) {
    return boundary.with(NodeField.INTERRUPTING, false);
  }

  /**
   * A etapa guardada pelas bordas entre o Início e a tarefa "after"; cada
   * borda leva à tarefa "r-" mais o id dela.
   */
  public static Graph guarded(Node middle, Node... boundaries) {
    return ErrorGraphs.guarded(middle, boundaries)
        .withDeclarations(declarations());
  }

  /**
   * O subprocesso "sp": a tarefa "t1", o evento "x" que lança a escalação e a
   * tarefa "t3".
   */
  public static Node escalatingSubprocess(String... escalationIds) {
    Graph inner = graph(
        List.of(node("is", NodeKind.START), RunGraphs.task("t1"),
            throwing("x", NodeKind.THROW_EVENT, escalationIds),
            RunGraphs.task("t3"), end("y")),
        List.of(link("is", "t1"), link("t1", "x"), link("x", "t3"),
            link("t3", "y")));
    return RunGraphs.subprocess("sp", inner);
  }

  /**
   * O subprocesso "sp" com dois ramos: "t1" até o fim "x", que lança a
   * escalação, e "t2" até o fim "y".
   */
  public static Node escalatingEndSubprocess(String escalationId) {
    Graph inner = graph(
        List.of(node("is", NodeKind.START), RunGraphs.split("p", "a", "b"),
            RunGraphs.task("t1"), RunGraphs.task("t2"),
            throwing("x", NodeKind.END, escalationId), end("y")),
        List.of(link("is", "p"), link("p", "a", "t1"), link("p", "b", "t2"),
            link("t1", "x"), link("t2", "y")));
    return RunGraphs.subprocess("sp", inner);
  }

  private static Node defining(Node node, String... escalationIds) {
    List<EventDefinition> definitions = new ArrayList<>();
    for (int index = 0; index < escalationIds.length; index++) {
      String suffix = index == 0 ? "" : "-" + index;
      definitions.add(EventDefinition.EscalationDefinition
          .of("def-" + node.id() + suffix, escalationIds[index]));
    }
    return node.with(NodeField.EVENT_DEFINITIONS, definitions);
  }
}
