package dev.processplatform.run.core.domain.model;

import java.util.Optional;

/**
 * Como uma pessoa resolve um incidente (ADR 0043): repetir a etapa como
 * ativação nova, seguir sem os valores, concluir com os valores informados,
 * reabrir a tarefa com outro responsável ou registrar o efeito incerto como
 * falha, que lança o erro do processo para a borda da etapa.
 */
public enum ResolutionKind {
  RETRY("retry"),
  SKIP("skip"),
  CONFIRM("confirm"),
  REASSIGN("reassign"),
  FAIL("fail");

  private final String value;

  ResolutionKind(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  public static Optional<ResolutionKind> fromValue(String value) {
    for (ResolutionKind kind : values()) {
      if (kind.value.equals(value)) {
        return Optional.of(kind);
      }
    }
    return Optional.empty();
  }

  /** As resoluções que escolhem a saída quando a etapa tem escolhas. */
  boolean followsAnExit() {
    return this == SKIP || this == CONFIRM;
  }
}
