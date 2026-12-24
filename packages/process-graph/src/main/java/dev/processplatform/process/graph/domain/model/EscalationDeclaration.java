package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Uma situação de negócio que o processo sinaliza e trata sem parar, a
 * {@code Escalation} do BPMN: o nome, o {@code escalationCode} pelo qual o
 * lançamento casa com a captura e a estrutura da carga.
 *
 * <p>
 * NOTE: {@code escalationCode} e {@code structureRef} podem faltar ([0..1]); a
 * captura de uma escalação sem código pega qualquer uma.
 */
public record EscalationDeclaration(String id, String name,
    String escalationCode, String structureRef,
    List<Documentation> documentation,
    Map<String, Object> extensionElements) implements BaseElement {

  public EscalationDeclaration {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(name, "name");
    documentation = List.copyOf(documentation);
    extensionElements = Extensions.copy(extensionElements);
  }
}
