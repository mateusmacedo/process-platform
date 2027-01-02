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
      EnumSet.complementOf(
          EnumSet.copyOf(OperationType.replacingWhatExists()))),
  /** Pediu uma mudança qualquer no processo salvo que está aberto. */
  CHANGE_PROCESS("changeProcess", AssistancePermission.UPDATE_PROCESSES,
      EnumSet.allOf(OperationType.class)),
  /** Descreveu a condição do ramo selecionado. */
  EDIT_BRANCH("editBranch", AssistancePermission.UPDATE_PROCESSES,
      EnumSet.of(OperationType.SET_BRANCH_COMPARISON)),
  /** Descreveu quando o campo selecionado aparece ou é obrigatório. */
  EDIT_FIELD("editField", AssistancePermission.UPDATE_PROCESSES,
      EnumSet.of(OperationType.SET_FIELD_RULE)),
  /** Descreveu o prazo do bloco selecionado. */
  EDIT_DEADLINE("editDeadline", AssistancePermission.UPDATE_PROCESSES,
      EnumSet.of(OperationType.SET_DEADLINE)),
  /**
   * Quer ajuda para preencher um campo de texto de uma tarefa. Não muda o
   * desenho, e por isso não traz operação.
   */
  FILL_FIELD("fillField", AssistancePermission.COMPLETE_TASKS,
      EnumSet.noneOf(OperationType.class));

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

  /** Tudo o que a intenção exige da pessoa. */
  public Set<AssistancePermission> permissions() {
    return this == FILL_FIELD
        ? Set.of(permission, AssistancePermission.READ_TASKS)
        : Set.of(AssistancePermission.READ_PROCESSES, permission);
  }

  /**
   * O que quem pediu precisa ter para ler a sugestão. Na de preenchimento vale
   * tudo o que o pedido exige, porque o conteúdo é o de uma tarefa.
   */
  Set<AssistancePermission> permissionsToRead() {
    return this == FILL_FIELD ? permissions() : Set.of(permission);
  }

  /**
   * WHY: o trecho usado vem de uma tarefa cuja visibilidade é por pessoa, e
   * {@code suggestions:read} não a alcança.
   */
  boolean isReadableByAuthorOnly() {
    return this == FILL_FIELD;
  }

  /** Se a resposta desenha o nível inteiro, e não ajusta um item dele. */
  public boolean drawsTheLevel() {
    return this == DESCRIBE_PROCESS || this == CHANGE_PROCESS;
  }

  boolean allows(OperationType operation) {
    return operations.contains(operation);
  }

  public static Optional<SuggestionIntent> of(String value) {
    return Arrays.stream(values())
        .filter(intent -> intent.value.equals(value)).findFirst();
  }
}
