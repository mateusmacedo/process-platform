package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Os erros declarados dos testes (ADR 0043, semântica 4), o Fim que os lança e
 * a borda que os captura. A definição de cada nó tem o id {@code def-<nó>}.
 */
public final class ErrorGraphs {

  public static final String STOCK_CODE = "NO_STOCK";
  public static final String CREDIT_CODE = "NO_CREDIT";

  private ErrorGraphs() {
  }

  /**
   * O erro de estoque ({@code estoque}), com a estrutura da carga, e o de
   * crédito ({@code credito}), sem ela.
   */
  public static Declarations declarations() {
    ItemDeclaration failure = new ItemDeclaration("falha",
        ItemDeclaration.Kind.INFORMATION, false,
        new ItemDeclaration.Structure(List.of(
            ActivityField.of("motivo", "Motivo", ActivityField.Type.TEXT,
                true),
            ActivityField.of("valor", "Valor", ActivityField.Type.NUMBER,
                false),
            ActivityField.of("urgente", "Urgente", ActivityField.Type.BOOLEAN,
                false))),
        List.of(), Map.of());
    return new Declarations(List.of(failure),
        List.of(error("estoque", "SemEstoque", STOCK_CODE, "falha"),
            error("credito", "SemCredito", CREDIT_CODE, null)),
        List.of());
  }

  public static ErrorDeclaration error(String id, String name, String code,
      String structureRef) {
    return new ErrorDeclaration(id, name, code, structureRef, List.of(),
        Map.of());
  }

  /** O Fim, sem desfecho escolhido, que lança o erro declarado. */
  public static Node throwing(String id, String errorId) {
    return defining(node(id, NodeKind.END), errorId);
  }

  /** A borda que captura o erro; sem {@code errorId}, qualquer um. */
  public static Node catching(String id, String parentId, String errorId) {
    return defining(RunGraphs.exception(id, parentId), errorId);
  }

  /** A borda que guarda a carga capturada na chave. */
  public static Node capturing(Node boundary, String key) {
    return boundary.with(NodeField.EVENT_OUTPUTS,
        List.of(new EventOutput("def-" + boundary.id(), key)));
  }

  /**
   * O Início, o nó do meio, a tarefa "after" e o Fim; cada borda leva à tarefa
   * {@code r-<borda>}.
   */
  public static Graph guarded(Node middle, Node... boundaries) {
    List<Node> nodes = new ArrayList<>(List.of(node("s", NodeKind.START),
        middle, RunGraphs.task("after"), end("e")));
    List<Edge> edges = new ArrayList<>(List.of(link("s", middle.id()),
        link(middle.id(), "after"), link("after", "e")));
    for (Node boundary : boundaries) {
      String recovery = "r-" + boundary.id();
      nodes.add(boundary);
      nodes.add(RunGraphs.task(recovery));
      edges.add(link(boundary.id(), recovery));
      edges.add(link(recovery, "e"));
    }
    return graph(nodes, edges).withDeclarations(declarations());
  }

  /**
   * O subprocesso "sp" com "t1", que leva ao Fim "x" do erro de estoque, ao
   * lado de "t2".
   */
  public static Node failingSubprocess() {
    Graph inner = graph(
        List.of(node("is", NodeKind.START), RunGraphs.split("p", "a", "b"),
            RunGraphs.task("t1"), RunGraphs.task("t2"),
            throwing("x", "estoque"), end("y")),
        List.of(link("is", "p"), link("p", "a", "t1"), link("p", "b", "t2"),
            link("t1", "x"), link("t2", "y")));
    return RunGraphs.subprocess("sp", inner);
  }

  private static Node defining(Node node, String errorId) {
    return node.with(NodeField.EVENT_DEFINITIONS, List.of(
        EventDefinition.ErrorDefinition.of("def-" + node.id(), errorId)));
  }
}
