package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Quem conversa numa colaboração, o {@code Participant} do BPMN: o processo
 * que ele usa, as empresas ({@code PartnerEntity}) e os papéis
 * ({@code PartnerRole}) do espaço que ele representa, pelos ids do cadastro de
 * parceiros, e se o Pool dele é desenhado com contorno.
 *
 * <p>
 * NOTE: {@code name} pode faltar ([0..1]); {@code processRef} falta na
 * caixa-preta.
 */
public record Participant(String id, String name,
    ParticipantProcess processRef, boolean outlined,
    List<String> partnerEntityRefs, List<String> partnerRoleRefs,
    List<Documentation> documentation,
    Map<String, Object> extensionElements)
    implements
      BaseElement,
      InteractionNode {

  public Participant {
    Objects.requireNonNull(id, "id");
    partnerEntityRefs = List.copyOf(partnerEntityRefs);
    partnerRoleRefs = List.copyOf(partnerRoleRefs);
    documentation = List.copyOf(documentation);
    extensionElements = Extensions.copy(extensionElements);
  }

  /** O participante com o contorno padrão, sem parceiros nem textos. */
  public static Participant of(String id, String name,
      ParticipantProcess processRef) {
    return new Participant(id, name, processRef,
        outlinedByDefault(processRef), List.of(), List.of(), List.of(),
        Map.of());
  }

  /**
   * O contorno do Pool quando o documento não diz: sem contorno no próprio
   * processo e com contorno nos outros.
   */
  public static boolean outlinedByDefault(ParticipantProcess processRef) {
    return !(processRef instanceof ParticipantProcess.Self);
  }

  /** O participante é o próprio processo do documento. */
  public boolean isSelf() {
    return processRef instanceof ParticipantProcess.Self;
  }

  /** O contorno é o padrão, e por isso o documento não o grava. */
  public boolean hasDefaultOutline() {
    return outlined == outlinedByDefault(processRef);
  }

  public Participant withPartners(List<String> entityRefs,
      List<String> roleRefs) {
    return new Participant(id, name, processRef, outlined, entityRefs,
        roleRefs, documentation, extensionElements);
  }

  public Participant withOutline(boolean newOutlined) {
    return new Participant(id, name, processRef, newOutlined,
        partnerEntityRefs, partnerRoleRefs, documentation, extensionElements);
  }
}
