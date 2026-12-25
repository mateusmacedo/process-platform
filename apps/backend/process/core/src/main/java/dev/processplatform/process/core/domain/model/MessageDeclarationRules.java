package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.MessageDeclaration;
import dev.processplatform.process.graph.domain.model.MessageRetention;
import dev.processplatform.process.graph.domain.model.Names;

/**
 * As mensagens declaradas no processo: nome único, porque o envio e a espera se
 * casam por ele, a estrutura da carga existente e que não seja uma coleção, e o
 * prazo de retenção, quando há um, dentro do que a plataforma guarda.
 */
final class MessageDeclarationRules {

  private MessageDeclarationRules() {
  }

  static List<ValidationIssue> of(Declarations declarations) {
    List<ValidationIssue> issues = new ArrayList<>();
    Set<String> names = new HashSet<>();
    for (MessageDeclaration message : declarations.messages()) {
      String name = Names.trim(message.name());
      if (name.isEmpty()) {
        issues.add(ValidationIssue.ofDeclaration("missing-message-name",
            message.id(), "Uma mensagem está sem nome."));
      } else if (!names.add(name)) {
        issues.add(ValidationIssue.ofDeclaration("repeated-message-name",
            message.id(),
            "Mais de uma mensagem se chama \"" + name + "\"."));
      }
      issues.addAll(DeclarationRules.structureIssues(declarations,
          message.id(), message.itemRef(), "A mensagem \"" + name + "\"",
          "collection-message-structure"));
      if (message.retention() != null
          && MessageRetention.of(message.retention()).isEmpty()) {
        issues.add(ValidationIssue.ofDeclaration("message-retention",
            message.id(), "A mensagem \"" + name + "\" precisa de um prazo de "
                + "retenção de 1 minuto a " + MessageRetention.MAX.toDays()
                + " dias."));
      }
    }
    return issues;
  }
}
