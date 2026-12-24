package dev.processplatform.access.core.domain.model;

import java.util.Arrays;

import dev.processplatform.access.core.AccessError;

/**
 * NOTE: os tipos de agrupamento do diretório do workspace: grupo, cargo e
 * unidade. A organização não é um tipo, porque ela é o workspace inteiro. O
 * código de cada um é contrato da API e dado gravado.
 */
public enum GroupKind {
  GROUP("group"),
  POSITION("position"),
  UNIT("unit");

  private final String code;

  GroupKind(String code) {
    this.code = code;
  }

  public String code() {
    return code;
  }

  public static GroupKind fromCode(String code) {
    return Arrays.stream(values()).filter(kind -> kind.code.equals(code))
        .findFirst().orElseThrow(() -> AccessError
            .invalidInput("Tipo de agrupamento desconhecido: " + code));
  }
}
