package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * O conteúdo de uma comunicação entre dois participantes, a {@code Message} do
 * BPMN: o nome, pelo qual o envio casa com a espera em qualquer processo, e a
 * estrutura da carga.
 *
 * <p>
 * NOTE: {@code itemRef} pode faltar ([0..1]); a mensagem sem ele não leva
 * dados. {@code retention} é o prazo em que ela fica guardada quando chega
 * antes da espera ({@link MessageRetention}), uma extensão da plataforma; sem
 * ele, não é guardada.
 */
public record MessageDeclaration(String id, String name, String itemRef,
    String retention, List<Documentation> documentation,
    Map<String, Object> extensionElements) implements BaseElement {

  public MessageDeclaration {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(name, "name");
    documentation = List.copyOf(documentation);
    extensionElements = Extensions.copy(extensionElements);
  }

  /** A mensagem que não é guardada. */
  public MessageDeclaration(String id, String name, String itemRef,
      List<Documentation> documentation,
      Map<String, Object> extensionElements) {
    this(id, name, itemRef, null, documentation, extensionElements);
  }
}
