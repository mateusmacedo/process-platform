package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * O dado que um evento de captura entrega ao processo numa definição, o par
 * {@code EventDefinition} e {@code DataOutput} do BPMN: a carga capturada fica
 * em {@code etapas.<key>.<campo>}.
 *
 * <p>
 * NOTE: sem a saída de uma definição, a carga não sai do evento.
 */
public record EventOutput(String definitionId, String key) {

  public EventOutput {
    Objects.requireNonNull(definitionId, "definitionId");
    Objects.requireNonNull(key, "key");
  }
}
