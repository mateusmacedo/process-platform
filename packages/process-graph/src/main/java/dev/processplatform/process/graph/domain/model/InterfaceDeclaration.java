package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Uma interface de serviço declarada no processo, a {@code Interface} do BPMN:
 * o nome e o conjunto de operações que o serviço oferece.
 */
public record InterfaceDeclaration(String id, String name,
    List<OperationDeclaration> operations, List<Documentation> documentation,
    Map<String, Object> extensionElements) implements BaseElement {

  public InterfaceDeclaration {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(name, "name");
    operations = List.copyOf(operations);
    documentation = List.copyOf(documentation);
    extensionElements = Extensions.copy(extensionElements);
  }
}
