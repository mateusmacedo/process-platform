package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.EventDefinitions;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.InterfaceDeclaration;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.OperationRefs;

/**
 * A operação que vale num bloco do desenho: a que a pessoa escolheu
 * ({@code chosen}) ou, sem escolha, a embutida, com a interface dela.
 *
 * <p>
 * NOTE: sai da leitura do desenho e não é gravada, para o resumo das versões já
 * publicadas não mudar. {@code path} é o caminho de ids de subprocesso até o
 * nível do bloco, vazio no principal, e {@code definitionId} falta
 * ({@code null}) no bloco que troca a mensagem sem definição de evento.
 */
public record OperationInUse(List<String> path, String nodeId,
    String definitionId, String interfaceRef, String operationRef,
    boolean chosen) {

  public OperationInUse {
    path = List.copyOf(path);
    Objects.requireNonNull(nodeId, "nodeId");
    Objects.requireNonNull(interfaceRef, "interfaceRef");
    Objects.requireNonNull(operationRef, "operationRef");
  }

  /** As operações do desenho inteiro, na ordem dele. */
  public static List<OperationInUse> of(Graph graph) {
    List<OperationInUse> found = new ArrayList<>();
    collect(graph, graph.declarations(), List.of(), found);
    return found;
  }

  private static void collect(Graph level, Declarations declarations,
      List<String> path, List<OperationInUse> found) {
    for (Node node : level.nodes()) {
      ofNode(node, declarations, path).ifPresent(found::add);
      for (EventDefinition definition : EventDefinitions.of(node,
          declarations)) {
        ofDefinition(node, definition, declarations, path)
            .ifPresent(found::add);
      }
      Graph inner = node.data().process();
      if (inner != null) {
        List<String> innerPath = new ArrayList<>(path);
        innerPath.add(node.id());
        collect(inner, declarations, innerPath, found);
      }
    }
  }

  private static Optional<OperationInUse> ofNode(Node node,
      Declarations declarations, List<String> path) {
    boolean chosen = OperationRefs.chosenBy(node).isPresent();
    return OperationRefs.inForce(node)
        .flatMap(ref -> interfaceOf(ref, declarations)
            .map(owner -> new OperationInUse(path, node.id(), null, owner, ref,
                chosen)));
  }

  private static Optional<OperationInUse> ofDefinition(Node node,
      EventDefinition definition, Declarations declarations,
      List<String> path) {
    if (!(definition instanceof EventDefinition.MessageDefinition message)) {
      return Optional.empty();
    }
    boolean chosen = OperationRefs.chosenBy(message).isPresent();
    return OperationRefs.inForce(message)
        .flatMap(ref -> interfaceOf(ref, declarations)
            .map(owner -> new OperationInUse(path, node.id(), message.id(),
                owner, ref, chosen)));
  }

  /** A interface da operação, vazia quando o processo não a declara. */
  private static Optional<String> interfaceOf(String operationRef,
      Declarations declarations) {
    return switch (OperationRefs.originOf(operationRef)) {
      case CATALOG -> Optional.of(OperationRefs.CATALOG_INTERFACE);
      case PLATFORM -> Optional.of(OperationRefs.PLATFORM_INTERFACE);
      case DECLARED -> declarations.interfaces().stream()
          .filter(declared -> declared.operations().stream()
              .anyMatch(operation -> operation.id().equals(operationRef)))
          .map(InterfaceDeclaration::id).findFirst();
    };
  }
}
