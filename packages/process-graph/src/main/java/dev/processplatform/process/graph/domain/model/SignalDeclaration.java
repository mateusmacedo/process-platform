package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Um aviso difundido sem destinatário, o {@code Signal} do BPMN: o nome, pelo
 * qual o lançamento casa com a captura em qualquer processo, e a estrutura da
 * carga.
 *
 * <p>
 * NOTE: {@code structureRef} pode faltar ([0..1]).
 */
public record SignalDeclaration(String id, String name, String structureRef,
    List<Documentation> documentation,
    Map<String, Object> extensionElements) implements BaseElement {

  public SignalDeclaration {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(name, "name");
    documentation = List.copyOf(documentation);
    extensionElements = Extensions.copy(extensionElements);
  }
}
