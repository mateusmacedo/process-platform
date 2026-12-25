package dev.processplatform.process.document;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.Collaboration;
import dev.processplatform.process.graph.domain.model.MessageFlow;
import dev.processplatform.process.graph.domain.model.Participant;
import dev.processplatform.process.graph.domain.model.ParticipantProcess;

/**
 * Lê a colaboração do processo ({@code declarations.collaboration}): os
 * participantes e os fluxos de mensagem, com a leitura estrita do
 * {@link DeclarationReader}.
 *
 * <p>
 * NOTE: atributo do BPMN que ainda não tem efeito ({@code isClosed},
 * {@code messageRef}, {@code participantMultiplicity} e os demais) é membro
 * desconhecido e recusa o documento, para nada ser gravado e ignorado.
 */
final class CollaborationReader {

  static final String COLLABORATION = "collaboration";
  static final String ID = "id";
  static final String NAME = "name";
  static final String PARTICIPANTS = "participants";
  static final String MESSAGE_FLOWS = "messageFlows";
  static final String PROCESS_REF = "processRef";
  static final String SELF = "self";
  static final String DEFINITION_ID = "definitionId";
  static final String VERSION = "version";
  static final String OUTLINED = "outlined";
  static final String PARTNER_ENTITY_REFS = "partnerEntityRefs";
  static final String PARTNER_ROLE_REFS = "partnerRoleRefs";
  static final String SOURCE_REF = "sourceRef";
  static final String TARGET_REF = "targetRef";
  static final String PARTICIPANT_REF = "participantRef";
  static final String ELEMENT_REF = "elementRef";
  private static final String DOCUMENTATION = "documentation";
  private static final String EXTENSIONS = "extensionElements";
  private static final Set<String> COLLABORATION_MEMBERS = Set.of(ID, NAME,
      PARTICIPANTS, MESSAGE_FLOWS, DOCUMENTATION, EXTENSIONS);
  private static final Set<String> PARTICIPANT_MEMBERS = Set.of(ID, NAME,
      PROCESS_REF, OUTLINED, PARTNER_ENTITY_REFS, PARTNER_ROLE_REFS,
      DOCUMENTATION, EXTENSIONS);
  private static final Set<String> VERSION_MEMBERS = Set.of(DEFINITION_ID,
      NAME, VERSION);
  private static final Set<String> FLOW_MEMBERS = Set.of(ID, NAME, SOURCE_REF,
      TARGET_REF, DOCUMENTATION, EXTENSIONS);
  private static final Set<String> END_MEMBERS = Set.of(PARTICIPANT_REF,
      ELEMENT_REF);

  private CollaborationReader() {
  }

  /**
   * A colaboração de {@code declarations}, ou vazio quando o documento não traz
   * o membro.
   */
  static Optional<Collaboration> read(JsonNode declarations,
      DocumentPath path) {
    JsonNode json = declarations.get(COLLABORATION);
    if (DocumentPath.isAbsent(json)) {
      return Optional.empty();
    }
    DocumentPath at = path.member(COLLABORATION);
    JsonNode written = DeclarationReader.closed(json, at,
        COLLABORATION_MEMBERS);
    return Optional.of(new Collaboration(
        at.member(ID).text(written.get(ID)),
        at.member(NAME).optionalText(written.get(NAME)),
        participants(written.get(PARTICIPANTS), at.member(PARTICIPANTS)),
        messageFlows(written.get(MESSAGE_FLOWS), at.member(MESSAGE_FLOWS)),
        DeclarationReader.documentation(written.get(DOCUMENTATION),
            at.member(DOCUMENTATION)),
        DeclarationReader.extensions(written.get(EXTENSIONS),
            at.member(EXTENSIONS))));
  }

  private static List<Participant> participants(JsonNode json,
      DocumentPath path) {
    List<Participant> participants = new ArrayList<>();
    if (DocumentPath.isAbsent(json)) {
      return participants;
    }
    JsonNode items = path.array(json);
    for (int index = 0; index < items.size(); index++) {
      participants.add(participant(items.get(index), path.item(index)));
    }
    return participants;
  }

  private static Participant participant(JsonNode json, DocumentPath path) {
    JsonNode written = DeclarationReader.closed(json, path,
        PARTICIPANT_MEMBERS);
    ParticipantProcess process = process(written.get(PROCESS_REF),
        path.member(PROCESS_REF));
    return new Participant(path.member(ID).text(written.get(ID)),
        path.member(NAME).optionalText(written.get(NAME)), process,
        outlined(written.get(OUTLINED), path.member(OUTLINED), process),
        DeclarationReader.texts(written.get(PARTNER_ENTITY_REFS),
            path.member(PARTNER_ENTITY_REFS)),
        DeclarationReader.texts(written.get(PARTNER_ROLE_REFS),
            path.member(PARTNER_ROLE_REFS)),
        DeclarationReader.documentation(written.get(DOCUMENTATION),
            path.member(DOCUMENTATION)),
        DeclarationReader.extensions(written.get(EXTENSIONS),
            path.member(EXTENSIONS)));
  }

  /** O processo do participante, ou {@code null} na caixa-preta. */
  private static ParticipantProcess process(JsonNode json,
      DocumentPath path) {
    if (DocumentPath.isAbsent(json)) {
      return null;
    }
    if (path.object(json).has(SELF)) {
      return self(json, path);
    }
    JsonNode written = DeclarationReader.closed(json, path, VERSION_MEMBERS);
    return new ParticipantProcess.PublishedVersion(
        path.member(DEFINITION_ID).text(written.get(DEFINITION_ID)),
        path.member(NAME).text(written.get(NAME)),
        path.member(VERSION).integer(written.get(VERSION)));
  }

  /** O próprio processo só se escreve {@code { "self": true }}. */
  private static ParticipantProcess self(JsonNode json, DocumentPath path) {
    JsonNode written = DeclarationReader.closed(json, path, Set.of(SELF));
    DocumentPath at = path.member(SELF);
    if (!at.bool(written.get(SELF))) {
      throw at.refusal();
    }
    return new ParticipantProcess.Self();
  }

  private static boolean outlined(JsonNode json, DocumentPath path,
      ParticipantProcess process) {
    return DocumentPath.isAbsent(json)
        ? Participant.outlinedByDefault(process)
        : path.bool(json);
  }

  private static List<MessageFlow> messageFlows(JsonNode json,
      DocumentPath path) {
    List<MessageFlow> flows = new ArrayList<>();
    if (DocumentPath.isAbsent(json)) {
      return flows;
    }
    JsonNode items = path.array(json);
    for (int index = 0; index < items.size(); index++) {
      flows.add(messageFlow(items.get(index), path.item(index)));
    }
    return flows;
  }

  private static MessageFlow messageFlow(JsonNode json, DocumentPath path) {
    JsonNode written = DeclarationReader.closed(json, path, FLOW_MEMBERS);
    return new MessageFlow(path.member(ID).text(written.get(ID)),
        path.member(NAME).optionalText(written.get(NAME)),
        end(written.get(SOURCE_REF), path.member(SOURCE_REF)),
        end(written.get(TARGET_REF), path.member(TARGET_REF)),
        DeclarationReader.documentation(written.get(DOCUMENTATION),
            path.member(DOCUMENTATION)),
        DeclarationReader.extensions(written.get(EXTENSIONS),
            path.member(EXTENSIONS)));
  }

  private static MessageFlow.End end(JsonNode json, DocumentPath path) {
    JsonNode written = DeclarationReader.closed(json, path, END_MEMBERS);
    return new MessageFlow.End(
        path.member(PARTICIPANT_REF).text(written.get(PARTICIPANT_REF)),
        path.member(ELEMENT_REF).optionalText(written.get(ELEMENT_REF)));
  }
}
