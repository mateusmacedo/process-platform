package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A troca de mensagens entre dois participantes, o {@code MessageFlow} do
 * BPMN, da origem para o destino.
 *
 * <p>
 * NOTE: {@code name} pode faltar. O fluxo fica na colaboração e nunca entre as
 * ligações do desenho: nenhuma ficha passa por ele.
 */
public record MessageFlow(String id, String name, End sourceRef, End targetRef,
    List<Documentation> documentation,
    Map<String, Object> extensionElements) implements BaseElement {

  public MessageFlow {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(sourceRef, "sourceRef");
    Objects.requireNonNull(targetRef, "targetRef");
    documentation = List.copyOf(documentation);
    extensionElements = Extensions.copy(extensionElements);
  }

  /** O fluxo sem textos nem extensões. */
  public static MessageFlow of(String id, String name, End sourceRef,
      End targetRef) {
    return new MessageFlow(id, name, sourceRef, targetRef, List.of(),
        Map.of());
  }

  /**
   * Uma ponta do fluxo: o participante e, quando o fluxo entra no Pool, o
   * endereço do elemento no processo dele, com {@code /} entre os níveis de
   * subprocesso, como o motor endereça uma etapa.
   *
   * <p>
   * NOTE: {@code elementRef} falta quando o fluxo para na borda do Pool. O id
   * do elemento sozinho não basta: o processo duplicado nasce com os mesmos
   * ids, e a colaboração pode ter os dois.
   */
  public record End(String participantRef, String elementRef) {

    public End {
      Objects.requireNonNull(participantRef, "participantRef");
    }

    /** A ponta na borda do Pool do participante. */
    public static End ofPool(String participantRef) {
      return new End(participantRef, null);
    }

    public boolean isPool() {
      return elementRef == null;
    }

    /**
     * O nó da ponta em {@code process}, o processo do participante, em
     * qualquer nível de subprocesso; vazio na borda do Pool ou quando o
     * endereço não existe.
     */
    public Optional<Node> elementIn(Graph process) {
      if (isPool()) {
        return Optional.empty();
      }
      Graph level = process;
      Node found = null;
      for (String id : elementRef.split(RunRefs.SEPARATOR, -1)) {
        found = level == null ? null : level.node(id).orElse(null);
        level = found == null ? null : found.data().process();
      }
      return Optional.ofNullable(found);
    }
  }
}
