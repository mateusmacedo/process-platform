package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Uma chave composta que diz a que execução uma mensagem pertence, a
 * {@code CorrelationKey} do BPMN: as propriedades que são os campos dela.
 *
 * <p>
 * NOTE: fica nas definições do processo, como a colaboração definicional dele
 * (ADR 0057). {@code name} pode faltar, e a chave sem propriedade só serve ao
 * rascunho: a publicação a recusa quando o processo troca mensagens.
 */
public record CorrelationKey(String id, String name,
    List<String> correlationPropertyRefs, List<Documentation> documentation,
    Map<String, Object> extensionElements) implements BaseElement {

  public CorrelationKey {
    Objects.requireNonNull(id, "id");
    correlationPropertyRefs = List.copyOf(correlationPropertyRefs);
    documentation = List.copyOf(documentation);
    extensionElements = Extensions.copy(extensionElements);
  }

  /** O nome para exibir e registrar: o escrito ou, sem ele, o id. */
  public String displayName() {
    String written = RunStep.filled(name);
    return written == null ? id : written;
  }
}
