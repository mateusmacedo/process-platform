package dev.processplatform.assistance.core.domain.model;

import static dev.processplatform.assistance.core.domain.model.ContractFields.ASSIGNEE;
import static dev.processplatform.assistance.core.domain.model.ContractFields.BRANCH_ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.DATA_KEY;
import static dev.processplatform.assistance.core.domain.model.ContractFields.DATA_NODE_ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.EDGE_ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.FIELD_ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.FIELD_TYPE;
import static dev.processplatform.assistance.core.domain.model.ContractFields.ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.KEY;
import static dev.processplatform.assistance.core.domain.model.ContractFields.KIND;
import static dev.processplatform.assistance.core.domain.model.ContractFields.LABEL;
import static dev.processplatform.assistance.core.domain.model.ContractFields.NODE_ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.OPERATOR;
import static dev.processplatform.assistance.core.domain.model.ContractFields.OPTIONS;
import static dev.processplatform.assistance.core.domain.model.ContractFields.PORT;
import static dev.processplatform.assistance.core.domain.model.ContractFields.REQUIRED;
import static dev.processplatform.assistance.core.domain.model.ContractFields.SOURCE;
import static dev.processplatform.assistance.core.domain.model.ContractFields.TARGET_ID;
import static dev.processplatform.assistance.core.domain.model.ContractFields.VALUE;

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
  ADD_STEP("addStep", ID, KIND, LABEL),
  INSERT_STEP("insertStep", ID, EDGE_ID, PORT, KIND, LABEL),
  ADD_BRANCH("addBranch", ID, NODE_ID, LABEL),
  ADD_FIELD("addField", ID, NODE_ID, LABEL, FIELD_TYPE, KEY, REQUIRED, OPTIONS),
  CONNECT("connect", NODE_ID, PORT, TARGET_ID),
  SET_BRANCH_COMPARISON("setBranchComparison", NODE_ID, BRANCH_ID, DATA_NODE_ID,
      DATA_KEY, OPERATOR, VALUE),
  SET_FIELD_RULE("setFieldRule", NODE_ID, FIELD_ID, REQUIRED, DATA_KEY,
      OPERATOR, VALUE),
  SET_DEFAULT_BRANCH("setDefaultBranch", NODE_ID, BRANCH_ID),
  SET_ASSIGNEE("setAssignee", NODE_ID, ASSIGNEE),
  SET_DEADLINE("setDeadline", NODE_ID, VALUE);

  private final String value;
  private final List<String> fields;

  OperationType(String value, String... fields) {
    this.value = value;
    this.fields = List.of(fields);
  }

  public String value() {
    return value;
  }

  public static Optional<OperationType> of(String value) {
    return Arrays.stream(values()).filter(type -> type.value.equals(value))
        .findFirst();
  }

  /** Se a operação usa o campo do contrato; o trecho de origem, todas usam. */
  boolean uses(String field) {
    return SOURCE.equals(field) || fields.contains(field);
  }

  static List<String> codes() {
    return Arrays.stream(values()).map(OperationType::value).toList();
  }
}
