package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Os objetos de dados do desenho: documentam o dado que uma etapa lê ou
 * grava, e a execução não os conhece. É aqui, e só aqui, que se decide se uma
 * ligação é de dados: basta uma das pontas ser um objeto de dados.
 */
public final class DataObjects {

  private DataObjects() {
  }

  public static boolean isObject(Node node) {
    return node.kind() == NodeKind.DATA_OBJECT;
  }

  /** A ligação entre os dois nós diz um dado, e não por onde o fluxo segue. */
  public static boolean link(Node source, Node target) {
    return isObject(source) || isObject(target);
  }

  /**
   * O nível sem os objetos de dados e sem as ligações deles; sem nenhum, o
   * próprio nível.
   *
   * <p>
   * INVARIANT: quem segue o fluxo recebe o nível daqui, para o objeto de
   * dados não mudar o plano, o alcance, os ciclos nem os dados que uma etapa
   * enxerga.
   */
  public static Graph flowOf(Graph level) {
    Set<String> objects = new HashSet<>();
    List<Node> nodes = new ArrayList<>();
    for (Node node : level.nodes()) {
      if (isObject(node)) {
        objects.add(node.id());
      } else {
        nodes.add(node);
      }
    }
    if (objects.isEmpty()) {
      return level;
    }
    List<Edge> edges = new ArrayList<>();
    for (Edge edge : level.edges()) {
      if (!objects.contains(edge.source())
          && !objects.contains(edge.target())) {
        edges.add(edge);
      }
    }
    return new Graph(nodes, edges, level.lanes(), level.declarations());
  }
}
