package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;

/**
 * O plano de migração de um processo entre duas versões publicadas: o mapa
 * de nós da versão de origem para a de destino.
 *
 * <p>
 * WHY: o mapa começa pelos ids estáveis iguais nas duas versões, e só o nó
 * cujo id não bate precisa de edição. A revisão é o {@code If-Match} da
 * edição, para o plano lido não ser sobrescrito por outra pessoa.
 */
public record MigrationPlan(MigrationPlanId id, WorkspaceId workspace,
    ProcessRef from, ProcessRef to, Map<String, String> nodeMap,
    Revision revision, Actor author, Instant savedAt) {

  public MigrationPlan {
    if (!from.processId().equals(to.processId())) {
      throw MigrationError.planInvalid(
          "As versões de origem e de destino são de processos diferentes.");
    }
    if (from.version() == to.version()) {
      throw MigrationError.planInvalid(
          "A versão de destino é a mesma da origem.");
    }
    nodeMap = Map.copyOf(nodeMap);
  }

  public static MigrationPlan create(MigrationPlanId id, WorkspaceId workspace,
      ProcessRef from, ProcessRef to, Graph fromGraph, Graph toGraph,
      Actor author, Instant savedAt) {
    return new MigrationPlan(id, workspace, from, to,
        defaultNodeMap(fromGraph, toGraph), Revision.unsaved(), author,
        savedAt);
  }

  /** Mapa inicial: cada nó da origem que tem o mesmo id no destino. */
  static Map<String, String> defaultNodeMap(Graph from, Graph to) {
    Map<String, String> map = new LinkedHashMap<>();
    for (Node node : from.nodes()) {
      if (to.node(node.id()).isPresent()) {
        map.put(node.id(), node.id());
      }
    }
    return map;
  }

  /**
   * Troca o mapa se a revisão lida ainda for a atual; a revisão sobe a cada
   * troca, para a próxima edição e a análise saberem que o plano mudou.
   */
  public MigrationPlan withNodeMap(Map<String, String> newMap,
      Revision expected, Actor by, Instant at) {
    if (!revision.equals(expected)) {
      throw MigrationError.planStale(
          "O plano de migração mudou desde a leitura.");
    }
    return new MigrationPlan(id, workspace, from, to, newMap,
        revision.next(), by, at);
  }

  public Optional<String> targetOf(String sourceNodeId) {
    return Optional.ofNullable(nodeMap.get(sourceNodeId));
  }

  public List<String> sourceNodes() {
    return List.copyOf(nodeMap.keySet());
  }
}
