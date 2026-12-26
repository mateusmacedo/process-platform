package dev.processplatform.process.core.domain.model;

import java.util.List;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.ActivityBlocks;
import dev.processplatform.process.graph.domain.model.ActivityInForce;
import dev.processplatform.process.graph.domain.model.ActivityType;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.EndPointDeclaration;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.OperationDeclaration;
import dev.processplatform.process.graph.domain.model.OperationRefs;
import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

/**
 * O bloco cuja atividade tira os campos da operação que ele escolheu: ela
 * existe, tem um vínculo que a atividade sabe chamar e é do mesmo ponto de
 * acesso que a conexão.
 */
final class GuidedActivityRules {

  private GuidedActivityRules() {
  }

  static List<ValidationIssue> of(Graph level, Node node,
      ActivityTypes activities) {
    if (!ActivityIssues.runsActivity(node)) {
      return List.of();
    }
    return ActivityBlocks.activityOf(node).flatMap(activities::find)
        .filter(ActivityType::guidedByOperation)
        .map(activity -> issuesOf(node, activity, level.declarations()))
        .orElse(List.of());
  }

  /** A operação escolhida que não existe já é um problema do bloco. */
  private static List<ValidationIssue> issuesOf(Node node,
      ActivityType activity, Declarations declarations) {
    Optional<OperationDeclaration> operation = ActivityInForce
        .operationOf(node, declarations);
    if (operation.isEmpty() && OperationRefs.declaredBy(node).isPresent()) {
      return List.of();
    }
    return operation
        .filter(chosen -> ActivityInForce
            .bindingOf(chosen, declarations, activity).isPresent())
        .map(callable -> connectionIssue(node, callable, declarations)
            .stream().toList())
        .orElseGet(() -> List.of(EventRules.nodeIssue(
            "activity-without-binding", node,
            "a atividade \"" + activity.title() + "\" precisa da operação de "
                + "um contrato importado que ela saiba chamar",
            NodeField.OPERATION_REF)));
  }

  /** WHY: só avisa, porque a conexão que vale na execução é a do bloco. */
  private static Optional<ValidationIssue> connectionIssue(Node node,
      OperationDeclaration operation, Declarations declarations) {
    String chosen = node.data().text(NodeField.CONNECTION_ID);
    if (Names.isBlank(chosen)) {
      return Optional.empty();
    }
    return declarations.contractOf(operation)
        .flatMap(contract -> declarations.endPoint(contract.endPointRef()))
        .filter(endPoint -> usesAnother(endPoint, chosen))
        .map(endPoint -> EventRules.nodeIssue("operation-connection-mismatch",
            node, "a conexão do bloco não é a do ponto de acesso "
                + CollaborationIssues.quoted(endPoint.name(), endPoint.id())
                + ", o da operação",
            NodeField.CONNECTION_ID).warning());
  }

  private static boolean usesAnother(EndPointDeclaration endPoint,
      String connectionId) {
    return endPoint.connection()
        .filter(connection -> !connection.equals(connectionId)).isPresent();
  }
}
