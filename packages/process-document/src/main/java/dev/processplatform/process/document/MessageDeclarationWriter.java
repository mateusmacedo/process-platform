package dev.processplatform.process.document;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.MessageDeclaration;

/**
 * Escreve as mensagens declaradas por cima das que o documento já trazia, no
 * formato que o {@link MessageDeclarationReader} lê.
 */
final class MessageDeclarationWriter {

  private static final String MESSAGES = "messages";

  private MessageDeclarationWriter() {
  }

  /**
   * WHY: sem mensagens, o membro não é criado, para o documento que não o
   * trazia voltar igual.
   */
  static void write(ObjectNode declarations,
      List<MessageDeclaration> messages) {
    Map<String, JsonNode> old = DocumentWriter
        .byId(declarations.get(MESSAGES));
    if (messages.isEmpty() && !declarations.has(MESSAGES)) {
      return;
    }
    ArrayNode written = declarations.putArray(MESSAGES);
    for (MessageDeclaration message : messages) {
      written.add(message(message, old.get(message.id())));
    }
  }

  private static ObjectNode message(MessageDeclaration message,
      JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.put("id", message.id());
    written.put("name", message.name());
    DocumentWriter.putOrRemove(written, "itemRef", message.itemRef());
    DocumentWriter.putOrRemove(written, "retention", message.retention());
    DeclarationWriter.baseElement(written, message);
    return written;
  }
}
