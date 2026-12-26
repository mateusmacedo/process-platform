package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.ActivityBlocks;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.EventDefinitions;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageTasks;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.OperationDeclaration;
import dev.processplatform.process.graph.domain.model.OperationRefs;
import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

/**
 * A operação de serviço escolhida num bloco ou numa definição de mensagem: ela
 * existe, serve ao bloco e troca a mensagem que ele refere. No envio, é a de
 * entrada da operação; no recebimento, a de saída ou a de entrada.
 *
 * <p>
 * NOTE: sem escolha não há o que conferir, porque vale a operação embutida
 * ({@link OperationRefs#inForce(Node)}).
 */
final class OperationRules {

  /** O que impede a operação de trocar a mensagem, sem o dono dela. */
  private record Problem(String code, String text) {
  }

  private static final Problem UNKNOWN = new Problem("unknown-operation",
      "a operação escolhida não existe");
  private static final Problem NOT_MESSAGE = new Problem(
      "operation-not-message",
      "a operação de uma atividade do catálogo não recebe nem lança uma "
          + "mensagem declarada");
  private static final String MESSAGE_MISMATCH = "operation-message-mismatch";
  private static final Problem NOT_SENT = new Problem(MESSAGE_MISMATCH,
      "a mensagem escolhida não é a de entrada da operação");
  private static final Problem NOT_RECEIVED = new Problem(MESSAGE_MISMATCH,
      "a mensagem escolhida não é a de entrada nem a de saída da operação");

  private OperationRules() {
  }

  /** A operação escolhida no bloco ou nas definições de mensagem dele. */
  static List<ValidationIssue> of(Graph level, Node node,
      ActivityTypes activities) {
    Declarations declarations = level.declarations();
    return switch (node.kind()) {
      case AUTOMATED_TASK, SEND_MESSAGE -> OperationRefs.chosenBy(node)
          .map(ref -> blockIssues(node, ref, declarations, activities))
          .orElse(List.of());
      case RECEIVE_TASK -> receiveIssues(node, declarations);
      default -> eventIssues(node, declarations);
    };
  }

  private static List<ValidationIssue> blockIssues(Node node, String ref,
      Declarations declarations, ActivityTypes activities) {
    return switch (OperationRefs.originOf(ref)) {
      case PLATFORM -> platformIssues(node, ref);
      case CATALOG -> catalogIssues(node, ref);
      case DECLARED -> declarations.operation(ref).map(
          operation -> contractIssues(node, operation, declarations,
              activities))
          .orElseGet(() -> List.of(nodeIssue(node, UNKNOWN)));
    };
  }

  /** A operação da plataforma só publica a mensagem que a tarefa refere. */
  private static List<ValidationIssue> platformIssues(Node node, String ref) {
    if (node.kind() == NodeKind.AUTOMATED_TASK) {
      return List.of(EventRules.nodeIssue("operation-not-callable", node,
          "a operação da plataforma só envia e recebe mensagens; escolha a de "
              + "uma interface do processo ou a da atividade",
          NodeField.OPERATION_REF));
    }
    return MessageTasks.messageRefOf(node)
        .equals(OperationRefs.messageOf(ref))
            ? List.of()
            : List.of(nodeIssue(node, NOT_SENT));
  }

  /** A operação de uma atividade é a própria atividade que o bloco executa. */
  private static List<ValidationIssue> catalogIssues(Node node, String ref) {
    List<ValidationIssue> issues = new ArrayList<>();
    if (ActivityBlocks.activityOf(node)
        .filter(activity -> !activity.text().equals(ref)).isPresent()) {
      issues.add(EventRules.nodeIssue("operation-activity-mismatch", node,
          "a operação escolhida é a da atividade \"" + ref
              + "\", e o bloco executa outra",
          NodeField.OPERATION_REF));
    }
    if (MessageTasks.sendsMessage(node)) {
      issues.add(EventRules.nodeIssue(MESSAGE_MISMATCH, node,
          "a operação de uma atividade do catálogo não leva a mensagem "
              + "declarada; tire a mensagem ou escolha a operação de uma "
              + "interface do processo",
          NodeField.OPERATION_REF));
    }
    return issues;
  }

  /**
   * A operação declarada é o contrato, e a atividade do bloco a chama: a
   * mensagem enviada é a de entrada, e os dados e os erros dos dois combinam. A
   * atividade guiada tira os dados e os erros da própria operação, e não há o
   * que comparar.
   */
  private static List<ValidationIssue> contractIssues(Node node,
      OperationDeclaration operation, Declarations declarations,
      ActivityTypes activities) {
    List<ValidationIssue> issues = new ArrayList<>();
    if (MessageTasks.messageRefOf(node)
        .filter(message -> !message.equals(operation.inMessageRef()))
        .isPresent()) {
      issues.add(nodeIssue(node, NOT_SENT));
    }
    ActivityBlocks.activityOf(node).flatMap(activities::find)
        .filter(activity -> !activity.guidedByOperation())
        .ifPresent(activity -> issues.addAll(OperationContractRules.of(node,
            operation, declarations, activity)));
    return issues;
  }

  /** Sem a mensagem, o problema é a falta dela, e não a operação. */
  private static List<ValidationIssue> receiveIssues(Node node,
      Declarations declarations) {
    Optional<String> message = MessageTasks.messageRefOf(node);
    Optional<String> operation = OperationRefs.chosenBy(node);
    if (message.isEmpty() || operation.isEmpty()) {
      return List.of();
    }
    return exchangeProblem(operation.get(), message.get(), false, declarations)
        .map(problem -> List.of(nodeIssue(node, problem))).orElse(List.of());
  }

  /**
   * NOTE: o problema da própria definição reutilizável já sai nela
   * ({@link #ofDeclared}); no evento que a refere, só o de lançar uma mensagem
   * que a operação só devolve.
   */
  private static List<ValidationIssue> eventIssues(Node node,
      Declarations declarations) {
    boolean sends = node.kind() == NodeKind.THROW_EVENT
        || node.kind() == NodeKind.END;
    List<ValidationIssue> issues = new ArrayList<>();
    for (EventDefinition definition : EventDefinitions.of(node,
        declarations)) {
      boolean contained = node.data().eventDefinitions().contains(definition);
      if (contained
          || problemOf(definition, false, declarations).isEmpty()) {
        problemOf(definition, sends, declarations)
            .map(problem -> EventRules.issue(problem.code(), node,
                definition.id(), problem.text(), NodeField.EVENT_DEFINITIONS))
            .ifPresent(issues::add);
      }
    }
    return issues;
  }

  /** As definições de mensagem reutilizáveis, declaradas no processo. */
  static List<ValidationIssue> ofDeclared(Declarations declarations) {
    List<ValidationIssue> issues = new ArrayList<>();
    for (EventDefinition definition : declarations.eventDefinitions()) {
      problemOf(definition, false, declarations)
          .map(problem -> ValidationIssue.ofDeclaration(problem.code(),
              definition.id(), "A definição de evento \"" + definition.id()
                  + "\": " + problem.text() + "."))
          .ifPresent(issues::add);
    }
    return issues;
  }

  private static Optional<Problem> problemOf(EventDefinition definition,
      boolean sends, Declarations declarations) {
    if (!(definition instanceof EventDefinition.MessageDefinition message)
        || message.messageRef() == null) {
      return Optional.empty();
    }
    return OperationRefs.chosenBy(message).flatMap(operation -> exchangeProblem(
        operation, message.messageRef(), sends, declarations));
  }

  /** O que impede a operação de trocar a mensagem; vazio quando ela serve. */
  private static Optional<Problem> exchangeProblem(String ref, String message,
      boolean sends, Declarations declarations) {
    Problem mismatch = sends ? NOT_SENT : NOT_RECEIVED;
    return switch (OperationRefs.originOf(ref)) {
      case CATALOG -> Optional.of(NOT_MESSAGE);
      case PLATFORM -> ref.equals(OperationRefs.ofMessage(message))
          ? Optional.empty()
          : Optional.of(mismatch);
      case DECLARED -> {
        Optional<OperationDeclaration> operation = declarations.operation(ref);
        if (operation.isEmpty()) {
          yield Optional.of(UNKNOWN);
        }
        yield exchanges(operation.get(), message, sends)
            ? Optional.empty()
            : Optional.of(mismatch);
      }
    };
  }

  private static boolean exchanges(OperationDeclaration operation,
      String message, boolean sends) {
    boolean answered = !sends && message.equals(operation.outMessageRef());
    return answered || message.equals(operation.inMessageRef());
  }

  private static ValidationIssue nodeIssue(Node node, Problem problem) {
    return EventRules.nodeIssue(problem.code(), node, problem.text(),
        NodeField.OPERATION_REF);
  }
}
