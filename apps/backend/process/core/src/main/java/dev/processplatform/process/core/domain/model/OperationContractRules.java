package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.ActivityType;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.ErrorDeclaration;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.OperationDeclaration;

/**
 * A operação declarada diante da atividade que a chama: a mensagem de entrada
 * com a entrada da atividade, a de saída com a saída dela, e os erros com os
 * códigos de falha que ela devolve.
 *
 * <p>
 * NOTE: o mesmo campo com outro tipo impede a publicação, porque o valor não
 * serviria. O campo e o erro que a atividade não tem só avisam: a atividade
 * genérica leva os dados do contrato dentro de um campo dela.
 */
final class OperationContractRules {

  /** Um lado do contrato: os códigos dele e como a mensagem o nomeia. */
  private enum Side {
    INPUT("operation-input-type", "operation-input-uncovered", "entrada"),
    OUTPUT("operation-output-type", "operation-output-uncovered", "saída");

    private final String typeCode;
    private final String uncoveredCode;
    private final String noun;

    Side(String typeCode, String uncoveredCode, String noun) {
      this.typeCode = typeCode;
      this.uncoveredCode = uncoveredCode;
      this.noun = noun;
    }
  }

  private OperationContractRules() {
  }

  static List<ValidationIssue> of(Node node, OperationDeclaration operation,
      Declarations declarations, ActivityType activity) {
    List<ValidationIssue> issues = new ArrayList<>();
    issues.addAll(dataIssues(node, Side.INPUT,
        fieldsOf(operation.inMessageRef(), declarations), activity.input()));
    issues.addAll(dataIssues(node, Side.OUTPUT,
        fieldsOf(operation.outMessageRef(), declarations), activity.output()));
    issues.addAll(errorIssues(node, operation, declarations, activity));
    return issues;
  }

  private static List<ItemField> fieldsOf(String messageRef,
      Declarations declarations) {
    return declarations.message(messageRef).flatMap(declarations::structureOf)
        .map(ItemDeclaration::fields).orElse(List.of());
  }

  /** O objeto e a lista não casam com nenhum campo da atividade. */
  private static boolean sameKind(ItemField contract, ActivityField activity) {
    return contract instanceof ActivityField simple
        && valueKindOf(simple).equals(valueKindOf(activity));
  }

  private static List<ValidationIssue> dataIssues(Node node, Side side,
      List<ItemField> contract, List<ActivityField> activity) {
    List<ValidationIssue> issues = new ArrayList<>();
    List<String> uncovered = new ArrayList<>();
    for (ItemField field : contract) {
      Optional<ActivityField> match = activity.stream()
          .filter(found -> found.name().equals(field.name())).findFirst();
      if (match.isEmpty()) {
        uncovered.add(field.name());
      } else if (!sameKind(field, match.get())) {
        issues.add(EventRules.issue(side.typeCode, node, field.name(),
            "o campo \"" + field.name() + "\" da mensagem de " + side.noun
                + " da operação tem outro tipo na atividade",
            NodeField.OPERATION_REF));
      }
    }
    if (!uncovered.isEmpty()) {
      issues.add(EventRules.nodeIssue(side.uncoveredCode, node,
          "a atividade não tem na " + side.noun
              + " os campos da mensagem da operação: "
              + String.join(", ", uncovered),
          NodeField.OPERATION_REF).warning());
    }
    return issues;
  }

  /** O tipo do valor em JSON: data e lista fechada também são texto. */
  private static String valueKindOf(ActivityField field) {
    return switch (field.type()) {
      case TEXT, DATE, CHOICE -> "string";
      case NUMBER -> "number";
      case BOOLEAN -> "boolean";
    };
  }

  /** O catálogo que não diz os códigos da atividade não dá o que comparar. */
  private static List<ValidationIssue> errorIssues(Node node,
      OperationDeclaration operation, Declarations declarations,
      ActivityType activity) {
    if (activity.failureCodes().isEmpty()) {
      return List.of();
    }
    List<String> foreign = operation.errorRefs().stream()
        .flatMap(ref -> declarations.error(ref).stream())
        .map(ErrorDeclaration::errorCode)
        .filter(code -> code != null && !activity.failureCodes().contains(code))
        .distinct().toList();
    return foreign.isEmpty()
        ? List.of()
        : List.of(EventRules.nodeIssue("operation-error-not-returned", node,
            "a atividade não devolve estes erros da operação: "
                + String.join(", ", foreign),
            NodeField.OPERATION_REF).warning());
  }
}
