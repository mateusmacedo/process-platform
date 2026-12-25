package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.Collaboration;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Participant;
import dev.processplatform.process.graph.domain.model.ParticipantProcess;
import dev.processplatform.process.graph.domain.model.VersionRef;

/**
 * Os participantes da colaboração do processo: um só é o próprio processo, um
 * só Pool fica sem contorno, e os parceiros e as versões citadas existem no
 * workspace. Os fluxos de mensagem são do {@link MessageFlowRules}.
 */
final class CollaborationRules {

  static final String SELF_REPEATED = "participant-self-repeated";
  static final String OUTLINE_REPEATED = "pool-outline-repeated";
  static final String PROCESS_UNKNOWN = "participant-process-unknown";
  static final String PARTNER_UNKNOWN = "partner-unknown";
  private static final String THE_PARTICIPANT = "O participante ";

  private CollaborationRules() {
  }

  /** {@code graph} é o desenho principal, com as definições. */
  static List<ValidationIssue> of(Graph graph,
      CollaborationReferences references) {
    Optional<Collaboration> declared = graph.declarations().collaboration();
    if (declared.isEmpty()) {
      return List.of();
    }
    List<Participant> participants = declared.get().participants();
    List<ValidationIssue> issues = new ArrayList<>(
        repeatedSelves(participants));
    issues.addAll(repeatedOutlines(participants));
    for (Participant participant : participants) {
      processIssue(participant, references).ifPresent(issues::add);
      issues.addAll(unknownPartners(participant, "partnerEntityRefs",
          participant.partnerEntityRefs(), PartnerType.ENTITY, references));
      issues.addAll(unknownPartners(participant, "partnerRoleRefs",
          participant.partnerRoleRefs(), PartnerType.ROLE, references));
    }
    return issues;
  }

  private static List<ValidationIssue> repeatedSelves(
      List<Participant> participants) {
    List<ValidationIssue> issues = new ArrayList<>();
    boolean found = false;
    for (Participant participant : participants) {
      if (participant.isSelf() && found) {
        issues.add(ValidationIssue.ofDeclaration(SELF_REPEATED,
            participant.id(), THE_PARTICIPANT + nameOf(participant)
                + " repete o próprio processo, que só pode ser um"
                + " participante."));
      }
      found = found || participant.isSelf();
    }
    return issues;
  }

  private static List<ValidationIssue> repeatedOutlines(
      List<Participant> participants) {
    List<ValidationIssue> issues = new ArrayList<>();
    boolean found = false;
    for (Participant participant : participants) {
      if (!participant.outlined() && found) {
        issues.add(ValidationIssue.ofDeclaration(OUTLINE_REPEATED,
            participant.id(), "O Pool do participante " + nameOf(participant)
                + " está sem contorno, e só um Pool pode ficar assim."));
      }
      found = found || !participant.outlined();
    }
    return issues;
  }

  private static Optional<ValidationIssue> processIssue(
      Participant participant, CollaborationReferences references) {
    if (participant
        .processRef() instanceof ParticipantProcess.PublishedVersion(String definitionId, String processName, int number)
        && references.process(new VersionRef(definitionId, number)).isEmpty()) {
      return Optional.of(ValidationIssue.ofDeclaration(PROCESS_UNKNOWN,
          participant.id(), THE_PARTICIPANT + nameOf(participant)
              + " usa a versão " + number + " do processo "
              + CollaborationIssues.quoted(processName, definitionId)
              + ", que não existe neste espaço de trabalho."));
    }
    return Optional.empty();
  }

  /** O parceiro citado duas vezes na mesma lista é um problema só. */
  private static List<ValidationIssue> unknownPartners(Participant participant,
      String member, List<String> refs, PartnerType type,
      CollaborationReferences references) {
    String noun = type == PartnerType.ENTITY ? "uma empresa" : "um papel";
    List<ValidationIssue> issues = new ArrayList<>();
    for (String ref : new LinkedHashSet<>(refs)) {
      if (!references.hasPartner(ref, type)) {
        issues.add(CollaborationIssues.ofMemberItem(PARTNER_UNKNOWN,
            participant.id(), member, ref, THE_PARTICIPANT
                + nameOf(participant) + " cita " + noun
                + " que não existe nos parceiros deste espaço de trabalho."));
      }
    }
    return issues;
  }

  private static String nameOf(Participant participant) {
    return CollaborationIssues.quoted(participant.name(), participant.id());
  }
}
