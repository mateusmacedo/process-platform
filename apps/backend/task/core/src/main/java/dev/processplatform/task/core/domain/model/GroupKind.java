package dev.processplatform.task.core.domain.model;

import java.util.Optional;

/**
 * Os tipos de agrupamento do diretório do workspace, que é do {@code access}:
 * o grupo, o cargo e a unidade. A organização é o workspace inteiro, e quem a
 * indica escolhe qualquer membro.
 *
 * <p>
 * NOTE: {@code value} é o texto do contrato do {@code access} e do {@code task}
 * e {@code keyPrefix}, o começo da chave gravada; os dois são estáveis.
 */
public enum GroupKind {
  GROUP("group", "GROUP#"),
  POSITION("position", "POSITION#"),
  UNIT("unit", "UNIT#");

  private final String value;
  private final String keyPrefix;

  GroupKind(String value, String keyPrefix) {
    this.value = value;
    this.keyPrefix = keyPrefix;
  }

  public String value() {
    return value;
  }

  String keyPrefix() {
    return keyPrefix;
  }

  /** O tipo com esse texto; vazio quando o task não o conhece. */
  public static Optional<GroupKind> of(String value) {
    for (GroupKind kind : values()) {
      if (kind.value.equals(value)) {
        return Optional.of(kind);
      }
    }
    return Optional.empty();
  }
}
