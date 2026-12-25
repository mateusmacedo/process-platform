package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.BaseElement;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.ErrorDeclaration;
import dev.processplatform.process.graph.domain.model.EscalationDeclaration;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.SignalDeclaration;

/**
 * As definições do processo: ids e nomes únicos, referências existentes e o
 * recorte de campos do ADR 0035.
 */
final class DeclarationRules {

  private static final int MAX_PROPERTIES = 30;
  private static final int MAX_NAME = 40;
  private static final int MAX_TITLE = 80;
  private static final int MAX_OPTIONS = 50;
  private static final int MAX_OPTION = 80;
  private static final Pattern PROPERTY_NAME = Pattern.compile("\\w+");

  private DeclarationRules() {
  }

  /** {@code graph} é o desenho principal, com as definições. */
  static List<ValidationIssue> of(Graph graph) {
    Declarations declarations = graph.declarations();
    List<ValidationIssue> issues = new ArrayList<>(repeatedIds(graph));
    for (ItemDeclaration item : declarations.itemDefinitions()) {
      issues.addAll(itemIssues(item));
    }
    issues.addAll(errorIssues(declarations));
    issues.addAll(escalationIssues(declarations));
    issues.addAll(signalIssues(declarations));
    issues.addAll(MessageDeclarationRules.of(declarations));
    issues.addAll(InterfaceRules.of(declarations));
    for (EventDefinition definition : declarations.eventDefinitions()) {
      issues.addAll(referenceIssues(declarations, definition));
    }
    return issues;
  }

  private static List<ValidationIssue> repeatedIds(Graph graph) {
    Declarations declarations = graph.declarations();
    List<BaseElement> elements = new ArrayList<>(
        declarations.itemDefinitions());
    elements.addAll(declarations.errors());
    elements.addAll(declarations.escalations());
    elements.addAll(declarations.signals());
    elements.addAll(declarations.messages());
    elements.addAll(declarations.correlationProperties());
    elements.addAll(declarations.correlationKeys());
    elements.addAll(declarations.correlationSubscriptions());
    elements.addAll(InterfaceRules.elementsOf(declarations));
    elements.addAll(declarations.eventDefinitions());
    declarations.collaboration().ifPresent(collaboration -> {
      elements.add(collaboration);
      elements.addAll(collaboration.elements());
    });
    collectContained(graph, elements);
    Set<String> seen = new HashSet<>();
    Set<String> reported = new HashSet<>();
    List<ValidationIssue> issues = new ArrayList<>();
    for (BaseElement element : elements) {
      String id = element.id();
      if (!seen.add(id) && reported.add(id)) {
        issues.add(ValidationIssue.ofDeclaration("duplicate-declaration-id",
            id, "O id \"" + id + "\" é usado por mais de uma definição."));
      }
    }
    return issues;
  }

  private static void collectContained(Graph level,
      List<BaseElement> elements) {
    for (Node node : level.nodes()) {
      elements.addAll(node.data().eventDefinitions());
      Graph inner = node.data().process();
      if (inner != null) {
        collectContained(inner, elements);
      }
    }
  }

  private static List<ValidationIssue> itemIssues(ItemDeclaration item) {
    List<ValidationIssue> issues = new ArrayList<>();
    if (item.properties().size() > MAX_PROPERTIES) {
      issues.add(itemIssue("item-property-limit", item.id(),
          "A estrutura \"" + item.id() + "\" tem mais de " + MAX_PROPERTIES
              + " campos."));
    }
    for (ActivityField field : item.properties()) {
      String id = item.id() + "." + field.name();
      String where = "O campo \"" + field.name() + "\" da estrutura \""
          + item.id() + "\"";
      if (field.name().length() > MAX_NAME
          || !PROPERTY_NAME.matcher(field.name()).matches()) {
        issues.add(itemIssue("item-property-name", id, where
            + " precisa de um nome de até " + MAX_NAME
            + " letras, números ou \"_\"."));
      }
      if (field.title().length() > MAX_TITLE) {
        issues.add(itemIssue("item-property-title", id,
            where + " tem um título com mais de " + MAX_TITLE
                + " caracteres."));
      }
      if (field.options().size() > MAX_OPTIONS || field.options().stream()
          .anyMatch(option -> option.length() > MAX_OPTION)) {
        issues.add(itemIssue("item-property-options", id,
            where + " aceita até " + MAX_OPTIONS + " opções de até "
                + MAX_OPTION + " caracteres."));
      }
    }
    return issues;
  }

  private static List<ValidationIssue> errorIssues(Declarations declarations) {
    List<ValidationIssue> issues = new ArrayList<>();
    Set<String> names = new HashSet<>();
    for (ErrorDeclaration error : declarations.errors()) {
      String name = Names.trim(error.name());
      if (name.isEmpty()) {
        issues.add(itemIssue("missing-error-name", error.id(),
            "Um erro está sem nome."));
      } else if (!names.add(name)) {
        issues.add(itemIssue("repeated-error-name", error.id(),
            "Mais de um erro se chama \"" + name + "\"."));
      }
      issues.addAll(structureIssues(declarations, error.id(),
          error.structureRef(), "O erro \"" + name + "\"",
          "collection-error-structure"));
    }
    return issues;
  }

  private static List<ValidationIssue> escalationIssues(
      Declarations declarations) {
    List<ValidationIssue> issues = new ArrayList<>();
    Set<String> names = new HashSet<>();
    for (EscalationDeclaration escalation : declarations.escalations()) {
      String name = Names.trim(escalation.name());
      if (name.isEmpty()) {
        issues.add(itemIssue("missing-escalation-name", escalation.id(),
            "Uma escalação está sem nome."));
      } else if (!names.add(name)) {
        issues.add(itemIssue("repeated-escalation-name", escalation.id(),
            "Mais de uma escalação se chama \"" + name + "\"."));
      }
      issues.addAll(structureIssues(declarations, escalation.id(),
          escalation.structureRef(), "A escalação \"" + name + "\"",
          "collection-escalation-structure"));
    }
    return issues;
  }

  private static List<ValidationIssue> signalIssues(
      Declarations declarations) {
    List<ValidationIssue> issues = new ArrayList<>();
    Set<String> names = new HashSet<>();
    for (SignalDeclaration signal : declarations.signals()) {
      String name = Names.trim(signal.name());
      if (name.isEmpty()) {
        issues.add(itemIssue("missing-signal-name", signal.id(),
            "Um sinal está sem nome."));
      } else if (!names.add(name)) {
        issues.add(itemIssue("repeated-signal-name", signal.id(),
            "Mais de um sinal se chama \"" + name + "\"."));
      }
      issues.addAll(structureIssues(declarations, signal.id(),
          signal.structureRef(), "O sinal \"" + name + "\"",
          "collection-signal-structure"));
    }
    return issues;
  }

  /** {@code subject} é o dono da estrutura, como a mensagem o nomeia. */
  static List<ValidationIssue> structureIssues(
      Declarations declarations, String id, String structureRef,
      String subject, String collectionCode) {
    if (structureRef == null) {
      return List.of();
    }
    Optional<ItemDeclaration> item = declarations.item(structureRef);
    if (item.isEmpty()) {
      return List.of(itemIssue("unknown-item-definition", id,
          subject + " refere uma estrutura de dados que não existe."));
    }
    if (item.get().collection()) {
      return List.of(itemIssue(collectionCode, id,
          subject + " precisa de uma estrutura que não seja uma coleção."));
    }
    return List.of();
  }

  private static List<ValidationIssue> referenceIssues(
      Declarations declarations, EventDefinition definition) {
    return switch (definition) {
      case EventDefinition.ErrorDefinition error -> error.errorRef() == null
          || declarations.error(error.errorRef()).isPresent()
              ? List.of()
              : List.of(unknownReference("unknown-error", error.id(),
                  "um erro"));
      case EventDefinition.EscalationDefinition escalation -> escalation
          .escalationRef() == null
          || declarations.escalation(escalation.escalationRef()).isPresent()
              ? List.of()
              : List.of(unknownReference("unknown-escalation",
                  escalation.id(), "uma escalação"));
      case EventDefinition.SignalDefinition signal -> signal
          .signalRef() == null
          || declarations.signal(signal.signalRef()).isPresent()
              ? List.of()
              : List.of(unknownReference("unknown-signal", signal.id(),
                  "um sinal"));
      case EventDefinition.MessageDefinition message -> message
          .messageRef() == null
          || declarations.message(message.messageRef()).isPresent()
              ? List.of()
              : List.of(unknownReference("unknown-message", message.id(),
                  "uma mensagem"));
      case EventDefinition.TimerDefinition timer -> List.of();
    };
  }

  private static ValidationIssue unknownReference(String code, String id,
      String noun) {
    return itemIssue(code, id, "A definição de evento \"" + id + "\" refere "
        + noun + " que não existe.");
  }

  private static ValidationIssue itemIssue(String code, String itemId,
      String message) {
    return ValidationIssue.ofDeclaration(code, itemId, message);
  }
}
