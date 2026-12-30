package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RepeatedSteps;
import dev.processplatform.process.graph.domain.model.StepField;

/**
 * Campos a preencher precisam de nome, de nomes distintos no nó (o nome é o
 * que a pessoa lê ao resolver a etapa), quando são lista de opções, de ao
 * menos uma opção ({@code validation-step-fields.ts}) e, quando são lista, do
 * tipo dos itens: texto, número ou data (ADR 0041). O grupo precisa de 1 a 10
 * subcampos, com as mesmas regras de nome, de opções, de itens e de arquivo
 * dentro dele e sem valor inicial no grupo nem no subcampo. No "para cada" e na etapa que se repete, o campo não pode ser lista nem grupo,
 * porque o resultado de cada campo já é a lista dos itens. O campo de arquivo
 * precisa dos tipos e do tamanho que aceita, não tem valor inicial e só existe
 * na etapa que uma pessoa resolve (ADR 0053). Tipo de nó sem campos fica de
 * fora, e também o bloco que executa a atividade do catálogo, cujo resultado é
 * a saída dela (ADR 0044), e o envio de uma mensagem declarada, que não tem
 * resultado.
 */
final class StepFieldRules {

  static final Set<NodeKind> WITHOUT_A_PERSON = Set
      .of(NodeKind.AUTOMATED_TASK, NodeKind.SEND_MESSAGE);

  private static final String NO_INITIAL_VALUE = " não pode ter valor inicial.";

  private StepFieldRules() {
  }

  static List<ValidationIssue> of(Node node) {
    if (!node.type().hasStepFields()
        || ActivityIssues.worksByItself(node)) {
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
      issues.addAll(shapeIssues(node, field, fieldName));
    }
    issues.addAll(FieldCheckRules.of(node));
    return issues;
  }

  /** O que só a lista, o grupo ou o arquivo declaram. */
  private static List<ValidationIssue> shapeIssues(Node node, StepField field,
      String fieldName) {
    List<ValidationIssue> issues = new ArrayList<>();
    if (node.kind() == NodeKind.FOR_EACH || RepeatedSteps.isRepeated(node)) {
      nestedIssue(node, field, fieldName).ifPresent(issues::add);
    }
    if (field.lacksItemType()) {
      issues.add(fieldIssue("invalid-list-item-type", node, field,
          node.name() + ": a lista \"" + fieldName
              + "\" precisa do tipo dos itens: texto, número ou data."));
    }
    if (field.isGroup()) {
      issues.addAll(groupIssues(node, field, fieldName));
    }
    if (field.isFile()) {
      issues.addAll(fileIssues(node, field,
          node.name() + ": o campo de arquivo \"" + fieldName + "\""));
    }
    return issues;
  }

  private static List<ValidationIssue> fileIssues(Node node, StepField field,
      String where) {
    FileRules rules = field.file();
    List<ValidationIssue> issues = new ArrayList<>();
    if (WITHOUT_A_PERSON.contains(node.kind())) {
      issues.add(fieldIssue("file-without-person", node, field, where
          + " só pode ficar numa etapa que uma pessoa resolve."));
    }
    if (!Names.isBlank(field.initial())) {
      issues.add(fieldIssue("file-initial", node, field,
          where + NO_INITIAL_VALUE));
    }
    if (rules == null || !rules.hasKnownTypes()) {
      issues.add(fieldIssue("invalid-file-types", node, field,
          where + " precisa de ao menos um tipo de arquivo da lista."));
    }
    if (rules != null && !rules.hasValidSize()) {
      issues.add(fieldIssue("invalid-file-size", node, field,
          where + " aceita no máximo 500 KB por arquivo."));
    }
    return issues;
  }

  private static Optional<ValidationIssue> nestedIssue(Node node,
      StepField field, String fieldName) {
    if (!field.isList() && !field.isGroup()) {
      return Optional.empty();
    }
    String noun = field.isList() ? "uma lista" : "um grupo";
    return Optional.of(fieldIssue("for-each-list-field", node, field,
        node.name() + ": o resultado de cada item não pode ser " + noun
            + " (\"" + fieldName + "\")."));
  }

  private static List<ValidationIssue> groupIssues(Node node, StepField group,
      String groupName) {
    String where = node.name() + ": o grupo \"" + groupName + "\"";
    List<ValidationIssue> issues = new ArrayList<>();
    if (!Names.isBlank(group.initial())) {
      issues.add(fieldIssue("group-initial", node, group,
          where + NO_INITIAL_VALUE));
    }
    List<StepField> subfields = group.subfields();
    if (subfields.isEmpty()) {
      issues.add(fieldIssue("group-without-fields", node, group,
          where + " não tem subcampos."));
    }
    if (subfields.size() > StepField.MAX_GROUP_FIELDS) {
      issues.add(fieldIssue("too-many-group-fields", node, group,
          where + " passa de " + StepField.MAX_GROUP_FIELDS
              + " subcampos."));
    }
    Set<String> seen = new HashSet<>();
    int position = 0;
    for (StepField subfield : subfields) {
      position++;
      issues.addAll(subfieldIssues(node, subfield, position, seen, where));
    }
    return issues;
  }

  private static List<ValidationIssue> subfieldIssues(Node node,
      StepField subfield, int position, Set<String> seen, String where) {
    String key = Names.key(subfield.label());
    String subfieldName = "o subcampo \"" + subfield.nameAt(position) + "\"";
    List<ValidationIssue> issues = new ArrayList<>();
    if (key.isEmpty()) {
      issues.add(fieldIssue("unnamed-subfield", node, subfield,
          where + " tem o subcampo " + position + " sem nome."));
    } else if (!seen.add(key)) {
      issues.add(fieldIssue("duplicate-subfield", node, subfield,
          where + " tem mais de um subcampo chamado \""
              + subfield.nameAt(position) + "\"."));
    }
    if (subfield.lacksOptions()) {
      issues.add(fieldIssue("subfield-without-options", node, subfield,
          where + ": " + subfieldName + " não tem opções."));
    }
    if (!StepField.SUBFIELD_TYPES.contains(subfield.type())) {
      issues.add(fieldIssue("invalid-subfield-type", node, subfield,
          where + ": " + subfieldName
              + " precisa ser texto, texto longo, número, data, escolha, caixa,"
              + " lista ou arquivo."));
    }
    if (subfield.lacksItemType()) {
      issues.add(fieldIssue("invalid-list-item-type", node, subfield,
          where + ": " + subfieldName
              + " precisa do tipo dos itens: texto, número ou data."));
    }
    if (subfield.isFile()) {
      issues.addAll(
          fileIssues(node, subfield, where + ": " + subfieldName));
    }
    if (!Names.isBlank(subfield.initial())) {
      issues.add(fieldIssue("subfield-initial", node, subfield,
          where + ": " + subfieldName + NO_INITIAL_VALUE));
    }
    return issues;
  }

  private static ValidationIssue fieldIssue(String code, Node node,
      StepField field, String message) {
    return ValidationIssue.ofItemOfNode(code, field.id(), node.id(), message)
        .about(NodeField.FIELDS);
  }
}
