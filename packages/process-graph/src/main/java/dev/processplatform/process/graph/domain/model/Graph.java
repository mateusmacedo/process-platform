package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Um nível do desenho do processo: os nós, as ligações e as raias. O
 * processo principal é um {@code Graph}; o canvas interno de cada
 * subprocesso é outro, sem raias, guardado no nó dele.
 *
 * <p>
 * NOTE: as listas ficam na ordem do documento, que tem sentido: a ordem dos
 * nós decide, por exemplo, qual de dois blocos com o mesmo nome ganha a chave
 * sugerida sem número. Posição, tamanho e largura das raias são apresentação
 * e ficam fora do modelo.
 */
public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes,
    Declarations declarations) {

  private static final Graph EMPTY = new Graph(List.of(), List.of(),
      List.of());

  public Graph {
    nodes = List.copyOf(nodes);
    edges = List.copyOf(edges);
    lanes = List.copyOf(lanes);
    Objects.requireNonNull(declarations, "declarations");
  }

  /** O desenho sem definições declaradas. */
  public Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes) {
    this(nodes, edges, lanes, Declarations.empty());
  }

  public static Graph empty() {
    return EMPTY;
  }

  /** Um nível sem raias, como o canvas interno de um subprocesso. */
  public static Graph of(List<Node> nodes, List<Edge> edges) {
    return new Graph(nodes, edges, List.of());
  }

  /** O primeiro nó com o id, como o editor acha o nó. */
  public Optional<Node> node(String id) {
    for (Node node : nodes) {
      if (node.id().equals(id)) {
        return Optional.of(node);
      }
    }
    return Optional.empty();
  }

  public List<Edge> edgesInto(String nodeId) {
    List<Edge> found = new ArrayList<>();
    for (Edge edge : edges) {
      if (edge.target().equals(nodeId)) {
        found.add(edge);
      }
    }
    return found;
  }

  public List<Edge> edgesOutOf(String nodeId) {
    List<Edge> found = new ArrayList<>();
    for (Edge edge : edges) {
      if (edge.source().equals(nodeId)) {
        found.add(edge);
      }
    }
    return found;
  }

  public Graph withLanes(List<Lane> newLanes) {
    return new Graph(nodes, edges, newLanes, declarations);
  }

  /**
   * O desenho com as definições dadas. O canvas interno de um subprocesso não
   * as grava: quem o valida ou compila leva as do processo.
   */
  public Graph withDeclarations(Declarations newDeclarations) {
    return new Graph(nodes, edges, lanes, newDeclarations);
  }
}
