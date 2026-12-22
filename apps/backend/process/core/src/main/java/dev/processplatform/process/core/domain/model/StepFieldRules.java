package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.StepField;

/**
 * Campos a preencher precisam de nome, de nomes distintos no nó (o nome é o
 * que a pessoa lê ao resolver a etapa), quando são lista de opções, de ao
 * menos uma opção ({@code validation-step-fields.ts}) e, quando são lista, do
 * tipo dos itens: texto, número ou data (ADR 0041). No "para cada", o campo
 * não pode ser lista, porque o resultado de cada campo já é a lista dos
 * itens. Tipo de nó sem campos fica de fora, e também o bloco que executa a
 * atividade do catálogo, cujo resultado é a saída dela (ADR 0044).
 */
final class StepFieldRules {

  private StepFieldRules() {
  }

  static List<ValidationIssue> of(Node node) {
    if (!node.type().hasStepFields() || ActivityIssues.runsActivity(node)) {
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
      if (node.kind() == NodeKind.FOR_EACH && field.isList()) {
        issues.add(fieldIssue("for-each-list-field", node, field,
            name + ": o resultado de cada item não pode ser uma lista (\""
                + fieldName + "\")."));
      }
      if (field.lacksItemType()) {
        issues.add(fieldIssue("invalid-list-item-type", node, field,
            name + ": a lista \"" + fieldName
                + "\" precisa do tipo dos itens: texto, número ou data."));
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
