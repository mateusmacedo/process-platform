package dev.processplatform.assistance.core.domain.model;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/**
 * O que a pessoa pediu, com a permissão que o pedido exige e as operações que
 * a resposta pode trazer.
 */
public enum SuggestionIntent {
  /** Descreveu um procedimento e quer o desenho dele. */
  DESCRIBE_PROCESS("describeProcess", AssistancePermission.CREATE_PROCESSES,
      EnumSet.allOf(OperationType.class)),
  /** Descreveu a condição do ramo selecionado. */
  EDIT_BRANCH("editBranch", AssistancePermission.UPDATE_PROCESSES,
      EnumSet.of(OperationType.SET_BRANCH_COMPARISON)),
  /** Descreveu quando o campo selecionado aparece ou é obrigatório. */
  EDIT_FIELD("editField", AssistancePermission.UPDATE_PROCESSES,
      EnumSet.of(OperationType.SET_FIELD_RULE)),
  /** Descreveu o prazo do bloco selecionado. */
  EDIT_DEADLINE("editDeadline", AssistancePermission.UPDATE_PROCESSES,
      EnumSet.of(OperationType.SET_DEADLINE));

  private final String value;
  private final AssistancePermission permission;
  private final Set<OperationType> operations;

  SuggestionIntent(String value, AssistancePermission permission,
      Set<OperationType> operations) {
    this.value = value;
    this.permission = permission;
    this.operations = operations;
  }

  public String value() {
    return value;
  }

  public AssistancePermission permission() {
    return permission;
  }

  boolean allows(OperationType operation) {
    return operations.contains(operation);
  }

  public static Optional<SuggestionIntent> of(String value) {
    return Arrays.stream(values())
        .filter(intent -> intent.value.equals(value)).findFirst();
  }
}
