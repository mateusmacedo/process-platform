package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;

/**
 * Regra sem equivalente no editor (ADR 0041): cada ciclo do fluxo passa por
 * um Laço, que limita as voltas. A regra aponta a ligação que fecha o ciclo
 * sem Laço e, quando ela chega a uma Convergência, sugere trocá-la por um.
 *
 * <p>
 * NOTE: sem os Laços, o fluxo não pode ter ciclo. A busca em profundidade
 * parte do Início e depois de cada nó, na ordem do desenho, segue as
 * ligações na ordem do desenho e as exceções presas, e aponta cada ligação
 * que chega a um nó ainda no caminho aberto. A ligação inválida, que o
 * {@code invalid-edge} já aponta, fica de fora.
 */
final class UndeclaredLoopRule {

  static final String CODE = "undeclared-loop";

  private UndeclaredLoopRule() {
  }

  /** Um passo do fluxo: a ligação, ou a exceção presa ({@code edge} nulo). */
  private record Link(String target, Edge edge) {
  }

  private enum Visit {
    OPEN,
    CLOSED
  }

  static List<ValidationIssue> of(Graph graph) {
    Map<String, List<Link>> links = linksWithoutLoops(graph);
    Map<String, Visit> visits = new HashMap<>();
    List<ValidationIssue> issues = new ArrayList<>();
    for (String id : visitOrder(graph, links)) {
      if (!visits.containsKey(id)) {
        visit(graph, id, links, visits, issues);
      }
    }
    return issues;
  }

  private static void visit(Graph graph, String id,
      Map<String, List<Link>> links, Map<String, Visit> visits,
      List<ValidationIssue> issues) {
    visits.put(id, Visit.OPEN);
    for (Link link : links.get(id)) {
      Visit target = visits.get(link.target());
      if (target == null) {
        visit(graph, link.target(), links, visits, issues);
      } else if (target == Visit.OPEN && link.edge() != null) {
        issues.add(issueOf(graph, link.edge()));
      }
    }
    visits.put(id, Visit.CLOSED);
  }

  /** O Início primeiro; depois, cada nó na ordem do desenho. */
  private static List<String> visitOrder(Graph graph,
      Map<String, List<Link>> links) {
    List<String> order = new ArrayList<>();
    for (Node node : graph.nodes()) {
      if (node.kind() == NodeKind.START && links.containsKey(node.id())) {
        order.add(node.id());
      }
    }
    order.addAll(links.keySet());
    return order;
  }

  private static Map<String, List<Link>> linksWithoutLoops(Graph graph) {
    Map<String, List<Link>> links = new LinkedHashMap<>();
    for (Node node : graph.nodes()) {
      if (inFlow(node)) {
        links.put(node.id(), new ArrayList<>());
      }
    }
    for (Edge edge : graph.edges()) {
      boolean valid = ConnectionProblem.of(graph, edge).isEmpty();
      List<Link> from = links.get(edge.source());
      if (valid && from != null && links.containsKey(edge.target())) {
        from.add(new Link(edge.target(), edge));
      }
    }
    for (Node node : graph.nodes()) {
      List<Link> from = node.parentId() == null
          ? null
          : links.get(node.parentId());
      if (from != null && links.containsKey(node.id())) {
        from.add(new Link(node.id(), null));
      }
    }
    return links;
  }

  private static boolean inFlow(Node node) {
    return node.kind() != NodeKind.LOOP && node.kind() != NodeKind.ANNOTATION;
  }

  private static ValidationIssue issueOf(Graph graph, Edge edge) {
    Node source = graph.node(edge.source()).orElseThrow();
    Node target = graph.node(edge.target()).orElseThrow();
    String message = source.name() + ": a conexão para \"" + target.name()
        + "\" fecha um ciclo sem um Laço.";
    if (target.kind() == NodeKind.MERGE) {
      message += " Troque a Convergência \"" + target.name()
          + "\" por um Laço.";
    }
    return ValidationIssue.ofEdge(CODE, edge.id(), message);
  }
}
