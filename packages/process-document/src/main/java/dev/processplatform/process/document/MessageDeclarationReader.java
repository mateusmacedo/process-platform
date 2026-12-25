package dev.processplatform.process.document;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.MessageDeclaration;

/**
 * Lê as mensagens declaradas no processo e a definição de evento que refere uma
 * delas, com a mesma leitura estrita do {@link DeclarationReader}.
 */
final class MessageDeclarationReader {

  private static final String ID = "id";
  private static final String NAME = "name";
  private static final String ITEM_REF = "itemRef";
  private static final String RETENTION = "retention";
  private static final String MESSAGE_REF = "messageRef";
  private static final String OPERATION_REF = "operationRef";
  private static final String DOCUMENTATION = "documentation";
  private static final String EXTENSIONS = "extensionElements";
  private static final Set<String> MESSAGE_MEMBERS = Set.of(ID, NAME, ITEM_REF,
      RETENTION, DOCUMENTATION, EXTENSIONS);
  private static final Set<String> DEFINITION_MEMBERS = Set.of(ID, "type",
      MESSAGE_REF, OPERATION_REF, DOCUMENTATION, EXTENSIONS);

  private MessageDeclarationReader() {
  }

  /** As mensagens, ou nenhuma quando o documento não traz o membro. */
  static List<MessageDeclaration> messages(JsonNode json, DocumentPath path) {
    List<MessageDeclaration> declared = new ArrayList<>();
    if (DocumentPath.isAbsent(json)) {
      return declared;
    }
    JsonNode items = path.array(json);
    for (int index = 0; index < items.size(); index++) {
      declared.add(message(items.get(index), path.item(index)));
    }
    return declared;
  }

  private static MessageDeclaration message(JsonNode json, DocumentPath path) {
    JsonNode message = DeclarationReader.closed(json, path, MESSAGE_MEMBERS);
    return new MessageDeclaration(path.member(ID).text(message.get(ID)),
        path.member(NAME).text(message.get(NAME)),
        path.member(ITEM_REF).optionalText(message.get(ITEM_REF)),
        path.member(RETENTION).optionalText(message.get(RETENTION)),
        DeclarationReader.documentation(message.get(DOCUMENTATION),
            path.member(DOCUMENTATION)),
        DeclarationReader.extensions(message.get(EXTENSIONS),
            path.member(EXTENSIONS)));
  }

  static EventDefinition definition(JsonNode json, DocumentPath path) {
    JsonNode definition = DeclarationReader.closed(json, path,
        DEFINITION_MEMBERS);
    return new EventDefinition.MessageDefinition(
        path.member(ID).text(definition.get(ID)),
        path.member(MESSAGE_REF).optionalText(definition.get(MESSAGE_REF)),
        path.member(OPERATION_REF)
            .optionalText(definition.get(OPERATION_REF)),
        DeclarationReader.documentation(definition.get(DOCUMENTATION),
            path.member(DOCUMENTATION)),
        DeclarationReader.extensions(definition.get(EXTENSIONS),
            path.member(EXTENSIONS)));
  }
}
