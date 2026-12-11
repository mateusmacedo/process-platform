package dev.playground.process.core.domain.model;

import dev.playground.process.graph.domain.model.Names;
import dev.playground.process.graph.domain.model.Node;
import dev.playground.process.graph.domain.model.NodeField;
import dev.playground.process.graph.domain.model.StepField;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Campos a preencher precisam de nome, de nomes distintos no nó (o nome é o
 * que a pessoa lê ao resolver a etapa) e, quando são lista, de ao menos uma
 * opção ({@code validation-step-fields.ts}). Tipo de nó sem campos fica de
 * fora.
 */
final class StepFieldRules {

  private StepFieldRules() {
  }

  static List<ValidationIssue> of(Node node) {
    if (!node.type().hasStepFields()) {
      return List.of();
    }
    String name = node.name();
    List<ValidationIssue> issues = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    int position = 0;
    for (StepField field : node.data().fields()) {
      position++;
      String key = Names.key(field.label());
      String fieldName = field.nameAt(position);
      if (key.isEmpty()) {
        issues.add(fieldIssue("unnamed-field", node, field,
            name + ": o campo " + position
                + " de \"Campos a preencher\" está sem nome."));
      } else if (seen.contains(key)) {
        issues.add(fieldIssue("duplicate-field", node, field,
            name + ": há mais de um campo chamado \"" + fieldName + "\"."));
      }
      seen.add(key);
      if (field.lacksOptions()) {
        issues.add(fieldIssue("field-without-options", node, field,
            name + ": a lista \"" + fieldName + "\" não tem opções."));
      }
    }
    return issues;
  }

  private static ValidationIssue fieldIssue(String code, Node node,
      StepField field, String message) {
    return ValidationIssue.ofItemOfNode(code, field.id(), node.id(), message)
        .about(NodeField.FIELDS);
  }
}
