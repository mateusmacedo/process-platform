package dev.playground.process.core.domain.model;

import dev.playground.process.graph.domain.model.Assignee;
import dev.playground.process.graph.domain.model.Branch;
import dev.playground.process.graph.domain.model.CalendarText;
import dev.playground.process.graph.domain.model.ConcurrentItems;
import dev.playground.process.graph.domain.model.Duration;
import dev.playground.process.graph.domain.model.LoopPasses;
import dev.playground.process.graph.domain.model.Names;
import dev.playground.process.graph.domain.model.Node;
import dev.playground.process.graph.domain.model.NodeField;
import dev.playground.process.graph.domain.model.Schedule;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Campos com formato próprio e o dado que cada modo pede, e o nome dos ramos,
 * como no editor ({@code validation-fields.ts}). O responsável é conferido
 * só na forma: a existência do papel ou da pessoa fica com quem atribui a
 * tarefa.
 */
final class FieldRules {

  private static final List<NodeField> DURATIONS = List.of(NodeField.DUE_IN,
      NodeField.DEADLINE, NodeField.DURATION, NodeField.TIMEOUT);

  private FieldRules() {
  }

  static List<ValidationIssue> formatIssues(Node node) {
    List<ValidationIssue> issues = new ArrayList<>(invalidDurations(node));
    issues.addAll(invalidAssignee(node));
    issues.addAll(modeIssues(node));
    return issues;
  }

  /**
   * Ramos precisam de nome, de nomes distintos (o nome vira o rótulo da porta)
   * e de um caminho padrão sem condição, porque ele é o que segue quando
   * nenhuma condição é atendida.
   */
  static List<ValidationIssue> branchNameIssues(Node node) {
    String name = node.name();
    List<ValidationIssue> issues = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    String defaultBranch = node.data().text(NodeField.DEFAULT_BRANCH_ID);
    for (Branch branch : node.data().branches()) {
      String key = Names.key(branch.label());
      if (key.isEmpty()) {
        issues.add(branchIssue("unnamed-branch", node, branch,
            name + ": há um ramo sem nome."));
      } else if (seen.contains(key)) {
        issues.add(branchIssue("duplicate-branch", node, branch,
            name + ": há mais de um ramo chamado \""
                + Names.trim(branch.label()) + "\"."));
      }
      seen.add(key);
      boolean isDefault = branch.id().equals(defaultBranch);
      if (isDefault && !Names.isBlank(branch.condition())) {
        issues.add(branchIssue("default-with-condition", node, branch,
            name + ": o caminho padrão \"" + branch.label()
                + "\" não pode ter condição."));
      }
    }
    return issues;
  }

  private static ValidationIssue branchIssue(String code, Node node,
      Branch branch, String message) {
    return ValidationIssue.ofNodeItem(code, node.id(), branch.id(), message)
        .about(NodeField.BRANCHES);
  }

  private static List<ValidationIssue> invalidDurations(Node node) {
    List<ValidationIssue> issues = new ArrayList<>();
    for (NodeField field : DURATIONS) {
      Duration value = node.data().duration(field);
      if (value != null && !value.isValid()) {
        String label = field.label().toLowerCase(Locale.ROOT);
        issues.add(ValidationIssue
            .ofNode("invalid-" + field.jsonName(), node.id(),
                node.name() + ": " + label + " inválido.")
            .about(field));
      }
    }
    return issues;
  }

  /**
   * Papel ou pessoa sem id, responsável do cartão com id ou forma
   * desconhecida.
   */
  private static List<ValidationIssue> invalidAssignee(Node node) {
    Assignee assignee = node.data().assignee();
    if (assignee == null || assignee.isValid()) {
      return List.of();
    }
    return List.of(ValidationIssue
        .ofNode("invalid-assignee", node.id(),
            node.name() + ": responsável inválido.")
        .about(NodeField.ASSIGNEE));
  }

  private static List<ValidationIssue> modeIssues(Node node) {
    return switch (node.kind()) {
      case START -> startModeIssues(node);
      case TIMER -> timerModeIssues(node);
      case EXCEPTION -> exceptionModeIssues(node);
      case END -> endModeIssues(node);
      case LOOP -> loopIssues(node);
      case FOR_EACH -> forEachIssues(node);
      default -> List.of();
    };
  }

  /** O máximo de passagens do Laço é um inteiro de 1 a 100 (ADR 0041). */
  private static List<ValidationIssue> loopIssues(Node node) {
    if (LoopPasses.isValid(node.data().number(NodeField.MAX_PASSES))) {
      return List.of();
    }
    return List.of(ValidationIssue
        .ofNode("invalid-max-passes", node.id(),
            node.name() + ": o máximo de passagens precisa ser um número"
                + " inteiro de " + LoopPasses.MIN + " a " + LoopPasses.MAX
                + ".")
        .about(NodeField.MAX_PASSES));
  }

  /** O teto de itens abertos do "para cada" é um inteiro de 1 a 10. */
  private static List<ValidationIssue> forEachIssues(Node node) {
    Double written = node.data().number(NodeField.MAX_CONCURRENCY);
    if (ConcurrentItems.isValid(written)) {
      return List.of();
    }
    return List.of(ValidationIssue
        .ofNode("invalid-max-concurrency", node.id(),
            node.name() + ": o número de itens ao mesmo tempo precisa ser um"
                + " número inteiro de " + ConcurrentItems.MIN + " a "
                + ConcurrentItems.MAX + ".")
        .about(NodeField.MAX_CONCURRENCY));
  }

  private static List<ValidationIssue> startModeIssues(Node node) {
    String trigger = node.data().text(NodeField.TRIGGER);
    Schedule schedule = node.data().schedule();
    if ("schedule".equals(trigger)
        && (schedule == null || !schedule.isValid())) {
      return List.of(modeIssue("missing-schedule", node,
          "o agendamento está incompleto", NodeField.SCHEDULE));
    }
    boolean noMessage = Names
        .isBlank(node.data().text(NodeField.TRIGGER_MESSAGE));
    if ("message".equals(trigger) && noMessage) {
      return List.of(modeIssue("missing-trigger-message", node,
          "indique a mensagem que inicia o processo",
          NodeField.TRIGGER_MESSAGE));
    }
    return List.of();
  }

  private static List<ValidationIssue> timerModeIssues(Node node) {
    if ("until".equals(node.data().text(NodeField.TIMER_MODE))) {
      if (CalendarText.isDateTime(node.data().text(NodeField.UNTIL))) {
        return List.of();
      }
      return List.of(modeIssue("missing-until", node,
          "indique a data e o horário", NodeField.UNTIL));
    }
    if (node.data().has(NodeField.DURATION)) {
      return List.of();
    }
    return List.of(modeIssue("missing-duration", node,
        "indique a duração da espera", NodeField.DURATION));
  }

  private static List<ValidationIssue> exceptionModeIssues(Node node) {
    boolean byTimeout = "timeout"
        .equals(node.data().text(NodeField.EXCEPTION_TRIGGER));
    if (byTimeout && !node.data().has(NodeField.TIMEOUT)) {
      return List.of(modeIssue("missing-timeout", node,
          "indique o tempo limite", NodeField.TIMEOUT));
    }
    return List.of();
  }

  private static List<ValidationIssue> endModeIssues(Node node) {
    boolean other = "other".equals(node.data().text(NodeField.OUTCOME));
    if (other && Names.isBlank(node.data().text(NodeField.OUTCOME_LABEL))) {
      return List.of(modeIssue("missing-outcome-label", node,
          "dê um nome ao desfecho", NodeField.OUTCOME_LABEL));
    }
    return List.of();
  }

  private static ValidationIssue modeIssue(String code, Node node,
      String text, NodeField field) {
    return ValidationIssue
        .ofNode(code, node.id(), node.name() + ": " + text + ".")
        .about(field);
  }
}
