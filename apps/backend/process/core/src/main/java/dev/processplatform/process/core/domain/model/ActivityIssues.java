package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.process.graph.domain.model.ActivityBlocks;
import dev.processplatform.process.graph.domain.model.ActivityProblem;
import dev.processplatform.process.graph.domain.model.ActivityRules;
import dev.processplatform.process.graph.domain.model.ConnectionUse;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageTasks;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

/**
 * Os blocos de atividade de um nível na semântica corrente (ADR 0044): os
 * problemas do bloco, pelas regras da lib, e os da conexão escolhida diante
 * das conexões do workspace (existe nele e é do tipo que a atividade usa).
 *
 * <p>
 * NOTE: cada nível confere só os próprios blocos; os dos canvas internos são
 * conferidos no nível deles, como os demais problemas.
 */
final class ActivityIssues {

  private ActivityIssues() {
  }

  static List<ValidationIssue> of(Graph level, ActivityTypes activities,
      WorkspaceConnections connections) {
    List<ValidationIssue> issues = new ArrayList<>();
    for (ActivityProblem problem : ActivityRules.of(level, activities)) {
      issues.add(ValidationIssue.ofActivity(problem));
    }
    for (Node node : level.nodes()) {
      if (ActivityBlocks.isActivityBlock(node)) {
        issues.addAll(connectionIssues(node, activities, connections));
      }
    }
    return issues;
  }

  /**
   * O bloco executa a atividade do catálogo na semântica que a publicação
   * grava: o resultado é a saída da atividade, e os campos a preencher, o
   * sistema, o destinatário e o canal desenhados ficam só como descrição.
   */
  static boolean runsActivity(Node node) {
    return ActivityBlocks.runsActivity(node, Semantics.CURRENT);
  }

  /**
   * O bloco age sem pessoa: executa a atividade ou é o envio de uma mensagem
   * declarada, que a plataforma publica. Os campos a preencher, o destinatário
   * e o canal desenhados ficam só como descrição.
   */
  static boolean worksByItself(Node node) {
    return runsActivity(node)
        || MessageTasks.publishes(node, Semantics.CURRENT);
  }

  private static List<ValidationIssue> connectionIssues(Node block,
      ActivityTypes activities, WorkspaceConnections connections) {
    List<ValidationIssue> issues = new ArrayList<>();
    for (ConnectionUse use : ActivityRules.connectionUses(single(block),
        activities)) {
      String typeInWorkspace = connections
          .typeOf(new ConnectionId(use.connectionId()))
          .map(ConnectionType::value).orElse(null);
      use.check(typeInWorkspace)
          .ifPresent(
              problem -> issues.add(ValidationIssue.ofActivity(problem)));
    }
    return issues;
  }

  /** O bloco sozinho, para os usos dele sem descer em outro canvas. */
  private static Graph single(Node block) {
    return Graph.of(List.of(block), List.of());
  }
}
