package dev.processplatform.access.core.domain.model;

import java.util.Arrays;

import dev.processplatform.access.core.AccessError;

/**
 * O que uma referência ao diretório aponta: a pessoa, o papel ou um dos
 * agrupamentos ({@link GroupKind}).
 *
 * <p>
 * NOTE: o código de cada um é contrato da API; o dos agrupamentos é o mesmo do
 * {@link GroupKind}.
 */
public enum ReferenceKind {
  PERSON("person"),
  ROLE("role"),
  GROUP(GroupKind.GROUP.code()),
  POSITION(GroupKind.POSITION.code()),
  UNIT(GroupKind.UNIT.code());

  private final String code;

  ReferenceKind(String code) {
    this.code = code;
  }

  public String code() {
    return code;
  }

  public static ReferenceKind fromCode(String code) {
    return Arrays.stream(values()).filter(kind -> kind.code.equals(code))
        .findFirst().orElseThrow(() -> AccessError
            .invalidInput("Tipo de referência desconhecido: " + code));
  }

  boolean names(DirectoryGroup group) {
    return code.equals(group.kind().code());
  }
}
