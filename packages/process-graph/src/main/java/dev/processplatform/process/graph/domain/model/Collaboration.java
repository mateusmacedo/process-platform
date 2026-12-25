package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Com quem o processo conversa, a {@code Collaboration} do BPMN: os
 * participantes e os fluxos de mensagem entre eles.
 *
 * <p>
 * NOTE: {@code name} pode faltar ([0..1]).
 */
public record Collaboration(String id, String name,
    List<Participant> participants, List<MessageFlow> messageFlows,
    List<Documentation> documentation,
    Map<String, Object> extensionElements) implements BaseElement {

  public Collaboration {
    Objects.requireNonNull(id, "id");
    participants = List.copyOf(participants);
    messageFlows = List.copyOf(messageFlows);
    documentation = List.copyOf(documentation);
    extensionElements = Extensions.copy(extensionElements);
  }

  /** A colaboração sem nome, textos nem extensões. */
  public static Collaboration of(String id, List<Participant> participants,
      List<MessageFlow> messageFlows) {
    return new Collaboration(id, null, participants, messageFlows, List.of(),
        Map.of());
  }

  /** A colaboração diz algo além do próprio id. */
  public boolean hasContent() {
    return !participants.isEmpty() || !messageFlows.isEmpty()
        || describesItself();
  }

  /** A colaboração tem nome, documentação ou extensões próprias. */
  public boolean describesItself() {
    return name != null || !documentation.isEmpty()
        || !extensionElements.isEmpty();
  }

  /** Só o que a colaboração diz de si, sem participantes nem fluxos. */
  public Collaboration withoutElements() {
    return new Collaboration(id, name, List.of(), List.of(), documentation,
        extensionElements);
  }

  /** Os participantes e, depois deles, os fluxos de mensagem. */
  public List<BaseElement> elements() {
    List<BaseElement> elements = new ArrayList<>(participants);
    elements.addAll(messageFlows);
    return elements;
  }

  /** O primeiro participante com o id. */
  public Optional<Participant> participant(String participantId) {
    for (Participant participant : participants) {
      if (participant.id().equals(participantId)) {
        return Optional.of(participant);
      }
    }
    return Optional.empty();
  }
}
