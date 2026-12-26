package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Uma operação de uma interface de serviço, a {@code Operation} do BPMN: o
 * nome, a mensagem de entrada, a de saída, quando a operação responde, e os
 * erros que ela pode devolver.
 *
 * <p>
 * NOTE: {@code inMessageRef} é exatamente uma ([1]) e fica vazia só no
 * rascunho em que ninguém a escolheu ainda; {@code outMessageRef} pode faltar
 * ([0..1]). {@code implementationRef} aponta o vínculo com o transporte
 * ({@link ServiceBinding}) e falta ({@code null}) na operação escrita à mão.
 */
public record OperationDeclaration(String id, String name, String inMessageRef,
    String outMessageRef, List<String> errorRefs,
    List<Documentation> documentation, Map<String, Object> extensionElements,
    String implementationRef) implements BaseElement {

  public OperationDeclaration {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(inMessageRef, "inMessageRef");
    errorRefs = List.copyOf(errorRefs);
    documentation = List.copyOf(documentation);
    extensionElements = Extensions.copy(extensionElements);
  }

  /** A operação sem vínculo com um transporte. */
  public OperationDeclaration(String id, String name, String inMessageRef,
      String outMessageRef, List<String> errorRefs,
      List<Documentation> documentation,
      Map<String, Object> extensionElements) {
    this(id, name, inMessageRef, outMessageRef, errorRefs, documentation,
        extensionElements, null);
  }
}
