package dev.processplatform.assistance.core.domain.model;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * A lista fechada do que uma proposta pode fazer no desenho, na ordem em que
 * se aplica: primeiro o que se cria, depois as ligações e por fim o que
 * preenche o que já existe.
 *
 * <p>
 * NOTE: não há operação de remover nem de religar (ADR 0065).
 */
public enum OperationType {
  ADD_STEP("addStep"),
  INSERT_STEP("insertStep"),
  ADD_BRANCH("addBranch"),
  ADD_FIELD("addField"),
  CONNECT("connect"),
  SET_BRANCH_COMPARISON("setBranchComparison"),
  SET_FIELD_RULE("setFieldRule"),
  SET_DEFAULT_BRANCH("setDefaultBranch"),
  SET_ASSIGNEE("setAssignee"),
  SET_DEADLINE("setDeadline");

  private final String value;

  OperationType(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  public static Optional<OperationType> of(String value) {
    return Arrays.stream(values()).filter(type -> type.value.equals(value))
        .findFirst();
  }

  static List<String> codes() {
    return Arrays.stream(values()).map(OperationType::value).toList();
  }
}
