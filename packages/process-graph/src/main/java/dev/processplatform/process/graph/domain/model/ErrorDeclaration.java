package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Um erro que o processo lança e captura, o {@code Error} do BPMN: o nome, o
 * {@code errorCode} pelo qual o lançamento casa com a captura e a estrutura da
 * carga.
 *
 * <p>
 * NOTE: {@code errorCode} e {@code structureRef} podem faltar ([0..1]); a
 * captura de um erro sem código pega qualquer um.
 */
public record ErrorDeclaration(String id, String name, String errorCode,
    String structureRef, List<Documentation> documentation,
    Map<String, Object> extensionElements) implements BaseElement {

  public ErrorDeclaration {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(name, "name");
    documentation = List.copyOf(documentation);
    extensionElements = Extensions.copy(extensionElements);
  }
}
