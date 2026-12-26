package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.BaseElement;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.EndPointDeclaration;
import dev.processplatform.process.graph.domain.model.InterfaceDeclaration;
import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.OperationDeclaration;
import dev.processplatform.process.graph.domain.model.ServiceBinding;
import dev.processplatform.process.graph.domain.model.ServiceContract;

/**
 * O contrato importado diante das interfaces do processo: a interface e a
 * operação apontam o que existe, e o ponto de acesso diz por qual conexão.
 *
 * <p>
 * NOTE: a conexão do ponto de acesso só avisa, porque a que vale na execução é
 * a do bloco.
 */
final class ServiceContractRules {

  private static final String UNKNOWN_IMPLEMENTATION = "unknown-implementation";

  private ServiceContractRules() {
  }

  /** Tudo o que divide os ids com as demais definições do processo. */
  static List<BaseElement> elementsOf(Declarations declarations) {
    List<BaseElement> elements = new ArrayList<>(declarations.endPoints());
    for (ServiceContract contract : declarations.serviceContracts()) {
      elements.add(contract);
      elements.addAll(contract.bindings());
    }
    return elements;
  }

  static List<ValidationIssue> of(Declarations declarations,
      WorkspaceConnections connections) {
    List<ValidationIssue> issues = new ArrayList<>();
    for (EndPointDeclaration endPoint : declarations.endPoints()) {
      connectionIssue(endPoint, connections).ifPresent(issues::add);
    }
    for (ServiceContract contract : declarations.serviceContracts()) {
      if (declarations.endPoint(contract.endPointRef()).isEmpty()) {
        issues.add(ValidationIssue.ofDeclaration("unknown-endpoint",
            contract.id(), "O contrato " + quoted(contract.name())
                + " precisa de um ponto de acesso que exista."));
      }
    }
    for (InterfaceDeclaration declared : declarations.interfaces()) {
      issues.addAll(implementationIssues(declared, declarations));
    }
    return issues;
  }

  private static Optional<ValidationIssue> connectionIssue(
      EndPointDeclaration endPoint, WorkspaceConnections connections) {
    String subject = "O ponto de acesso "
        + CollaborationIssues.quoted(endPoint.name(), endPoint.id());
    Optional<ConnectionId> connection = endPoint.connection()
        .map(ConnectionId::new);
    if (connection.isEmpty()) {
      return Optional.of(ValidationIssue
          .ofDeclaration("endpoint-connection-missing", endPoint.id(),
              subject + " está sem conexão.")
          .warning());
    }
    if (connection.flatMap(connections::typeOf).isEmpty()) {
      return Optional.of(ValidationIssue
          .ofDeclaration("endpoint-connection-unknown", endPoint.id(),
              subject + " usa uma conexão que não existe mais no workspace.")
          .warning());
    }
    return Optional.empty();
  }

  /**
   * NOTE: com o contrato da interface desconhecido, o problema é um só, o
   * dela: o de cada operação repetiria a mesma causa.
   */
  private static List<ValidationIssue> implementationIssues(
      InterfaceDeclaration declared, Declarations declarations) {
    Optional<ServiceContract> contract = declarations
        .serviceContract(declared.implementationRef());
    if (declared.implementationRef() != null && contract.isEmpty()) {
      return List.of(ValidationIssue.ofDeclaration(UNKNOWN_IMPLEMENTATION,
          declared.id(), "A interface " + quoted(declared.name())
              + " refere um contrato que não existe."));
    }
    List<ValidationIssue> issues = new ArrayList<>();
    for (OperationDeclaration operation : declared.operations()) {
      if (operation.implementationRef() != null) {
        issues.addAll(bindingIssues(operation,
            contract.flatMap(found -> found.bindingOf(operation)),
            declarations));
      }
    }
    return issues;
  }

  private static List<ValidationIssue> bindingIssues(
      OperationDeclaration operation, Optional<ServiceBinding> binding,
      Declarations declarations) {
    return binding
        .map(found -> new ServiceBindingRules(operation, found, declarations)
            .issues())
        .orElseGet(() -> List.of(ValidationIssue.ofDeclaration(
            UNKNOWN_IMPLEMENTATION, operation.id(),
            "A operação " + quoted(operation.name())
                + " refere um vínculo que o contrato da interface não tem.")));
  }

  static String quoted(String name) {
    return "\"" + Names.trim(name) + "\"";
  }
}
