package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.CanonicalGraph.array;
import static dev.processplatform.process.core.domain.model.CanonicalGraph.object;
import static dev.processplatform.process.core.domain.model.CanonicalGraph.putText;
import static dev.processplatform.process.core.domain.model.CanonicalGraph.string;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.MessageDeclaration;

/**
 * A forma canônica das mensagens declaradas no processo; o prazo só entra na
 * mensagem que tem um.
 */
final class CanonicalMessages {

  private CanonicalMessages() {
  }

  /**
   * WHY: sem mensagens, o membro fica de fora, para o resumo das versões já
   * publicadas não mudar.
   */
  static void put(Map<String, String> members,
      List<MessageDeclaration> declared) {
    if (declared.isEmpty()) {
      return;
    }
    List<String> messages = new ArrayList<>();
    for (MessageDeclaration message : declared) {
      messages.add(message(message));
    }
    members.put("messages", array(messages));
  }

  private static String message(MessageDeclaration message) {
    Map<String, String> members = CanonicalDeclarations.base(message);
    putText(members, "itemRef", message.itemRef());
    members.put("name", string(message.name()));
    putText(members, "retention", message.retention());
    return object(members);
  }
}
