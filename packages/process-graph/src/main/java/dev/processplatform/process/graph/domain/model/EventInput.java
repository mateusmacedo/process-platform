package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * O dado que um evento de lançamento leva numa definição, o par
 * {@code EventDefinition} e {@code DataInput} do BPMN: cada expressão preenche
 * um campo da estrutura do elemento referido.
 *
 * <p>
 * NOTE: sem a entrada de uma definição, o elemento sai sem dados.
 */
public record EventInput(String definitionId, List<DataMapping> mappings) {

  public EventInput {
    Objects.requireNonNull(definitionId, "definitionId");
    mappings = List.copyOf(mappings);
  }
}
