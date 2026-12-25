package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.MessageDeclaration;
import dev.processplatform.process.graph.domain.model.MessageTasks;
import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;

/**
 * A mensagem que um evento ou uma tarefa refere: exigida no processo
 * executável, declarada nele e com os dados compatíveis com a estrutura dela.
 */
final class MessageRules {

  private static final String UNKNOWN_MESSAGE = "unknown-message";
  private static final String UNKNOWN_TEXT = "a mensagem escolhida não existe";
  private static final String MISSING_REFERENCE = "missing-message-reference";

  private MessageRules() {
  }

  /** A tarefa de envio e a de recebimento; nenhum nos demais tipos. */
  static List<ValidationIssue> ofTask(Graph level, Node node) {
    return switch (node.kind()) {
      case SEND_MESSAGE -> sendIssues(node, level.declarations());
      case RECEIVE_TASK -> receiveIssues(node, level.declarations());
      default -> List.of();
    };
  }

  /**
   * NOTE: com uma operação de serviço, a atividade leva a mensagem, e os dados
   * são os da entrada dela ({@link OperationRules}).
   */
  private static List<ValidationIssue> sendIssues(Node node,
      Declarations declarations) {
    if (!MessageTasks.sendsMessage(node)) {
      return List.of();
    }
    boolean published = MessageTasks.sentByPlatform(node);
    List<ValidationIssue> issues = new ArrayList<>();
    if (published
        && !Names.isBlank(node.data().text(NodeField.ACTIVITY_TYPE))) {
      issues.add(EventRules.nodeIssue("message-with-activity", node,
          "escolha a mensagem ou a atividade; o envio de uma mensagem "
              + "declarada não executa uma atividade",
          NodeField.MESSAGE_REF));
    }
    Optional<MessageDeclaration> message = MessageTasks.messageOf(node,
        declarations);
    if (message.isEmpty()) {
      issues.add(EventRules.nodeIssue(UNKNOWN_MESSAGE, node, UNKNOWN_TEXT,
          NodeField.MESSAGE_REF));
    } else if (published) {
      issues.addAll(sentDataIssues(node, declarations, message.get()));
    }
    return issues;
  }

  /** Sem nenhuma expressão, o envio não tem Data Input e não leva dados. */
  private static List<ValidationIssue> sentDataIssues(Node node,
      Declarations declarations, MessageDeclaration message) {
    List<DataMapping> mappings = node.data().inputMappings();
    if (mappings.isEmpty()) {
      return List.of();
    }
    Optional<ItemDeclaration> item = declarations.structureOf(message)
        .filter(found -> found.structure() != null);
    if (item.isEmpty()) {
      return List.of(EventRules.nodeIssue("event-input-without-structure",
          node, "a mensagem enviada não tem estrutura de dados a preencher",
          NodeField.INPUT_MAPPINGS));
    }
    return PayloadRules.of(node, NodeField.INPUT_MAPPINGS, item.get(),
        mappings, "", "da mensagem");
  }

  private static List<ValidationIssue> receiveIssues(Node node,
      Declarations declarations) {
    if (MessageTasks.messageRefOf(node).isEmpty()) {
      return List.of(EventRules.nodeIssue(MISSING_REFERENCE, node,
          "escolha a mensagem que a tarefa espera", NodeField.MESSAGE_REF));
    }
    Optional<MessageDeclaration> message = MessageTasks.messageOf(node,
        declarations);
    if (message.isEmpty()) {
      return List.of(EventRules.nodeIssue(UNKNOWN_MESSAGE, node, UNKNOWN_TEXT,
          NodeField.MESSAGE_REF));
    }
    boolean structured = declarations.structureOf(message.get()).isPresent();
    if (structured || MessageTasks.outputKeyOf(node).isEmpty()) {
      return List.of();
    }
    return List.of(EventRules.nodeIssue("event-output-without-structure",
        node, "sem uma mensagem com estrutura de dados, nada é recebido",
        NodeField.OUTPUT_KEY).warning());
  }

  /** As definições do próprio evento que referem mensagem não declarada. */
  static List<ValidationIssue> unknownIssues(Node node,
      Declarations declarations) {
    List<ValidationIssue> issues = new ArrayList<>();
    for (EventDefinition definition : node.data().eventDefinitions()) {
      if (definition instanceof EventDefinition.MessageDefinition message
          && message.messageRef() != null
          && declarations.message(message.messageRef()).isEmpty()) {
        issues.add(EventRules.issue(UNKNOWN_MESSAGE, node, message.id(),
            UNKNOWN_TEXT, NodeField.EVENT_DEFINITIONS));
      }
    }
    return issues;
  }

  /** O evento que envia precisa dizer qual é a mensagem. */
  static List<ValidationIssue> sentIssues(Node node,
      EventDefinition.MessageDefinition definition) {
    return referenceIssues(node, definition,
        "escolha a mensagem que o bloco envia");
  }

  /** O evento que espera precisa dizer qual é a mensagem. */
  static List<ValidationIssue> awaitedIssues(Node node,
      List<EventDefinition> definitions) {
    List<ValidationIssue> issues = new ArrayList<>();
    for (EventDefinition definition : definitions) {
      if (definition instanceof EventDefinition.MessageDefinition message) {
        issues.addAll(referenceIssues(node, message,
            "escolha a mensagem que o bloco espera"));
      }
    }
    return issues;
  }

  private static List<ValidationIssue> referenceIssues(Node node,
      EventDefinition.MessageDefinition definition, String text) {
    return definition.messageRef() == null
        ? List.of(EventRules.issue(MISSING_REFERENCE, node, definition.id(),
            text, NodeField.EVENT_DEFINITIONS))
        : List.of();
  }
}
