package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * O que liga uma chave de correlação aos dados do processo, a
 * {@code CorrelationSubscription} do BPMN: a chave e um vínculo para cada
 * propriedade dela.
 *
 * <p>
 * NOTE: a chave com assinatura vale o que os dados dizem agora, e não o que a
 * primeira mensagem trouxe (ADR 0057). A assinatura sem o vínculo de alguma
 * propriedade só serve ao rascunho: a publicação a recusa.
 */
public record CorrelationSubscription(String id, String correlationKeyRef,
    List<CorrelationPropertyBinding> bindings,
    List<Documentation> documentation,
    Map<String, Object> extensionElements) implements BaseElement {

  public CorrelationSubscription {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(correlationKeyRef, "correlationKeyRef");
    bindings = List.copyOf(bindings);
    documentation = List.copyOf(documentation);
    extensionElements = Extensions.copy(extensionElements);
  }

  /** O vínculo da propriedade, vazio sem um para ela. */
  public Optional<CorrelationPropertyBinding> bindingFor(String propertyId) {
    for (CorrelationPropertyBinding binding : bindings) {
      if (binding.correlationPropertyRef().equals(propertyId)) {
        return Optional.of(binding);
      }
    }
    return Optional.empty();
  }
}
