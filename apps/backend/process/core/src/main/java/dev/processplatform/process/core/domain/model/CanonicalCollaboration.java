package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.CanonicalDeclarations.base;
import static dev.processplatform.process.core.domain.model.CanonicalGraph.array;
import static dev.processplatform.process.core.domain.model.CanonicalGraph.object;
import static dev.processplatform.process.core.domain.model.CanonicalGraph.putText;
import static dev.processplatform.process.core.domain.model.CanonicalGraph.string;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import dev.processplatform.process.graph.domain.model.Collaboration;
import dev.processplatform.process.graph.domain.model.MessageFlow;
import dev.processplatform.process.graph.domain.model.Participant;
import dev.processplatform.process.graph.domain.model.ParticipantProcess;

/**
 * A forma canônica da colaboração do processo, na mesma regra do
 * {@link CanonicalDeclarations}.
 */
final class CanonicalCollaboration {

  private static final String NAME = "name";

  private CanonicalCollaboration() {
  }

  /**
   * WHY: sem colaboração, o membro fica de fora, para o resumo das versões já
   * publicadas não mudar.
   */
  static void put(Map<String, String> declarations,
      Optional<Collaboration> collaboration) {
    collaboration.ifPresent(
        declared -> declarations.put("collaboration", text(declared)));
  }

  private static String text(Collaboration collaboration) {
    Map<String, String> members = base(collaboration);
    putText(members, NAME, collaboration.name());
    List<String> participants = new ArrayList<>();
    for (Participant participant : collaboration.participants()) {
      participants.add(participant(participant));
    }
    members.put("participants", array(participants));
    List<String> flows = new ArrayList<>();
    for (MessageFlow flow : collaboration.messageFlows()) {
      flows.add(messageFlow(flow));
    }
    members.put("messageFlows", array(flows));
    return object(members);
  }

  private static String participant(Participant participant) {
    Map<String, String> members = base(participant);
    putText(members, NAME, participant.name());
    if (participant.processRef() != null) {
      members.put("processRef", process(participant.processRef()));
    }
    if (!participant.hasDefaultOutline()) {
      members.put("outlined", String.valueOf(participant.outlined()));
    }
    members.put("partnerEntityRefs", texts(participant.partnerEntityRefs()));
    members.put("partnerRoleRefs", texts(participant.partnerRoleRefs()));
    return object(members);
  }

  private static String process(ParticipantProcess process) {
    Map<String, String> members = new TreeMap<>();
    switch (process) {
      case ParticipantProcess.Self self -> members.put("self", "true");
      case ParticipantProcess.PublishedVersion(String definitionId, String name, int version) -> {
        members.put("definitionId", string(definitionId));
        members.put(NAME, string(name));
        members.put("version", String.valueOf(version));
      }
    }
    return object(members);
  }

  private static String messageFlow(MessageFlow flow) {
    Map<String, String> members = base(flow);
    putText(members, NAME, flow.name());
    members.put("sourceRef", end(flow.sourceRef()));
    members.put("targetRef", end(flow.targetRef()));
    return object(members);
  }

  private static String end(MessageFlow.End end) {
    Map<String, String> members = new TreeMap<>();
    members.put("participantRef", string(end.participantRef()));
    putText(members, "elementRef", end.elementRef());
    return object(members);
  }

  private static String texts(List<String> texts) {
    List<String> items = new ArrayList<>();
    for (String text : texts) {
      items.add(string(text));
    }
    return array(items);
  }
}
