package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.StepField;

/**
 * As regras da conferência de um campo por API (ADR 0054): só o campo ou
 * subcampo de texto, numa etapa que uma pessoa resolve, com caminho e mensagem
 * válidos e uma conexão HTTP do workspace. O teto por etapa soma os dois.
 */
final class FieldCheckRules {

  private static final int MAX_PER_STEP = 5;

  private FieldCheckRules() {
  }

  /** Um campo ou subcampo e como a mensagem o chama. */
  private record Named(StepField field, String where) {
  }

  /** O que dá para conferir só com o bloco. */
  static List<ValidationIssue> of(Node node) {
    List<ValidationIssue> issues = new ArrayList<>();
    int checked = 0;
    for (Named named : named(node, node.data().fields())) {
      if (named.field().hasCheck()) {
        checked++;
        issues.addAll(checkIssues(node, named.field(), named.where()));
      }
    }
    if (checked > MAX_PER_STEP) {
      issues.add(ValidationIssue
          .ofNode("too-many-field-checks", node.id(), node.name()
              + " passa de " + MAX_PER_STEP + " campos conferidos por API.")
          .about(NodeField.FIELDS));
    }
    return issues;
  }

  /** As conexões que os campos do nível citam, diante das do workspace. */
  static List<ValidationIssue> connectionsOf(Graph level,
      WorkspaceConnections connections) {
    List<ValidationIssue> issues = new ArrayList<>();
    for (Node node : level.nodes()) {
      for (Named named : named(node, fieldsOf(node))) {
        if (named.field().hasCheck()) {
          connectionIssue(node, named.field(), named.where(), connections)
              .ifPresent(issues::add);
        }
      }
    }
    return issues;
  }

  /** As conexões dos campos, também nos canvas internos dos subprocessos. */
  static Set<ConnectionId> connectionIds(Graph graph) {
    Set<ConnectionId> used = new HashSet<>();
    for (Node node : graph.nodes()) {
      for (Named named : named(node, fieldsOf(node))) {
        StepField field = named.field();
        if (field.hasCheck() && field.check().hasConnection()) {
          used.add(new ConnectionId(field.check().connectionId()));
        }
      }
      Graph inner = node.data().process();
      if (node.kind() == NodeKind.SUBPROCESS && inner != null) {
        used.addAll(connectionIds(inner));
      }
    }
    return used;
  }

  private static List<StepField> fieldsOf(Node node) {
    if (!node.type().hasStepFields()
        || ActivityIssues.worksByItself(node)) {
      return List.of();
    }
    return node.data().fields();
  }

  private static List<Named> named(Node node, List<StepField> fields) {
    List<Named> named = new ArrayList<>();
    int position = 0;
    for (StepField field : fields) {
      position++;
      String where = node.name() + ": o campo \"" + field.nameAt(position)
          + "\"";
      named.add(new Named(field, where));
      int subposition = 0;
      for (StepField subfield : field.subfields()) {
        subposition++;
        named.add(new Named(subfield, where + ", subcampo \""
            + subfield.nameAt(subposition) + "\","));
      }
    }
    return named;
  }

  private static List<ValidationIssue> checkIssues(Node node, StepField field,
      String where) {
    FieldCheck check = field.check();
    List<ValidationIssue> issues = new ArrayList<>();
    if (!field.isText()) {
      issues.add(issue("field-check-type", node, field,
          where + " só pode ser conferido por API se for de texto."));
    }
    if (StepFieldRules.WITHOUT_A_PERSON.contains(node.kind())) {
      issues.add(issue("field-check-without-person", node, field, where
          + " só pode ser conferido numa etapa que uma pessoa resolve."));
    }
    if (!check.hasValidPath()) {
      issues.add(issue("invalid-field-check-path", node, field, where
          + " precisa de um caminho que comece com \"/\", tenha um só "
          + FieldCheck.VALUE + " ocupando um trecho ou um parâmetro e tenha "
          + "até " + FieldCheck.MAX_PATH + " caracteres."));
    }
    if (!check.hasValidMessage()) {
      issues.add(issue("invalid-field-check-message", node, field, where
          + " precisa de uma mensagem de recusa com até "
          + FieldCheck.MAX_MESSAGE + " caracteres."));
    }
    if (!check.hasKnownWhenUnavailable()) {
      issues.add(issue("invalid-field-check-unavailable", node, field, where
          + " precisa dizer se conclui ou não quando a API não responde."));
    }
    return issues;
  }

  private static Optional<ValidationIssue> connectionIssue(Node node,
      StepField field, String where, WorkspaceConnections connections) {
    FieldCheck check = field.check();
    if (!check.hasConnection()) {
      return Optional.of(issue("field-check-without-connection", node, field,
          where + " precisa de uma conexão para a conferência."));
    }
    Optional<ConnectionType> type = connections
        .typeOf(new ConnectionId(check.connectionId()));
    if (type.isEmpty()) {
      return Optional.of(issue("field-check-unknown-connection", node, field,
          where + " cita uma conexão que não existe no workspace."));
    }
    if (type.get() != ConnectionType.HTTP) {
      return Optional.of(issue("field-check-connection-type", node, field,
          where + " precisa de uma conexão HTTP."));
    }
    return Optional.empty();
  }

  private static ValidationIssue issue(String code, Node node,
      StepField field, String message) {
    return ValidationIssue.ofItemOfNode(code, field.id(), node.id(), message)
        .about(NodeField.FIELDS);
  }
}
