package dev.processplatform.process.document;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.BaseElement;
import dev.processplatform.process.graph.domain.model.Collaboration;
import dev.processplatform.process.graph.domain.model.MessageFlow;
import dev.processplatform.process.graph.domain.model.Participant;
import dev.processplatform.process.graph.domain.model.ParticipantProcess;

/**
 * Escreve a colaboração do processo por cima da que o documento já trazia, com
 * os participantes e os fluxos achados pelo id, no formato que o
 * {@link CollaborationReader} lê.
 */
final class CollaborationWriter {

  private CollaborationWriter() {
  }

  static void write(ObjectNode declarations,
      Optional<Collaboration> collaboration) {
    if (collaboration.isEmpty()) {
      declarations.remove(CollaborationReader.COLLABORATION);
    } else {
      declarations.set(CollaborationReader.COLLABORATION,
          collaboration(collaboration.get(),
              declarations.get(CollaborationReader.COLLABORATION)));
    }
  }

  private static ObjectNode collaboration(Collaboration collaboration,
      JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.put(CollaborationReader.ID, collaboration.id());
    DocumentWriter.putOrRemove(written, CollaborationReader.NAME,
        collaboration.name());
    writeElements(written, CollaborationReader.PARTICIPANTS,
        collaboration.participants(), CollaborationWriter::participant);
    writeElements(written, CollaborationReader.MESSAGE_FLOWS,
        collaboration.messageFlows(), CollaborationWriter::messageFlow);
    DeclarationWriter.baseElement(written, collaboration);
    return written;
  }

  private static ObjectNode participant(Participant participant,
      JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.put(CollaborationReader.ID, participant.id());
    DocumentWriter.putOrRemove(written, CollaborationReader.NAME,
        participant.name());
    writeProcess(written, participant.processRef());
    if (participant.hasDefaultOutline()) {
      written.remove(CollaborationReader.OUTLINED);
    } else {
      written.put(CollaborationReader.OUTLINED, participant.outlined());
    }
    writeTexts(written, CollaborationReader.PARTNER_ENTITY_REFS,
        participant.partnerEntityRefs());
    writeTexts(written, CollaborationReader.PARTNER_ROLE_REFS,
        participant.partnerRoleRefs());
    DeclarationWriter.baseElement(written, participant);
    return written;
  }

  /** A caixa-preta não tem {@code processRef}. */
  private static void writeProcess(ObjectNode participant,
      ParticipantProcess process) {
    if (process == null) {
      participant.remove(CollaborationReader.PROCESS_REF);
      return;
    }
    ObjectNode written = participant
        .putObject(CollaborationReader.PROCESS_REF);
    switch (process) {
      case ParticipantProcess.Self self ->
        written.put(CollaborationReader.SELF, true);
      case ParticipantProcess.PublishedVersion(String definitionId, String name, int version) ->
        written.put(CollaborationReader.DEFINITION_ID, definitionId)
            .put(CollaborationReader.NAME, name)
            .put(CollaborationReader.VERSION, version);
    }
  }

  private static ObjectNode messageFlow(MessageFlow flow, JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.put(CollaborationReader.ID, flow.id());
    DocumentWriter.putOrRemove(written, CollaborationReader.NAME, flow.name());
    written.set(CollaborationReader.SOURCE_REF, end(flow.sourceRef()));
    written.set(CollaborationReader.TARGET_REF, end(flow.targetRef()));
    DeclarationWriter.baseElement(written, flow);
    return written;
  }

  private static ObjectNode end(MessageFlow.End end) {
    ObjectNode written = DocumentWriter.JSON.objectNode();
    written.put(CollaborationReader.PARTICIPANT_REF, end.participantRef());
    DocumentWriter.putOrRemove(written, CollaborationReader.ELEMENT_REF,
        end.elementRef());
    return written;
  }

  /**
   * WHY: a lista vazia não é criada, para o documento que não a trazia voltar
   * igual.
   */
  private static <T extends BaseElement> void writeElements(ObjectNode target,
      String member, List<T> elements,
      BiFunction<T, JsonNode, ObjectNode> toJson) {
    if (elements.isEmpty() && !target.has(member)) {
      return;
    }
    Map<String, JsonNode> old = DocumentWriter.byId(target.get(member));
    ArrayNode written = target.putArray(member);
    for (T element : elements) {
      written.add(toJson.apply(element, old.get(element.id())));
    }
  }

  /**
   * WHY: a lista vazia não é criada, para o documento que não a trazia voltar
   * igual.
   */
  private static void writeTexts(ObjectNode target, String member,
      List<String> texts) {
    if (texts.isEmpty() && !target.has(member)) {
      return;
    }
    target.set(member, DeclarationWriter.texts(texts));
  }
}
