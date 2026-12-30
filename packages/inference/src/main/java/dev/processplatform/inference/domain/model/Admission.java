package dev.processplatform.inference.domain.model;

import java.util.Objects;

/**
 * A resposta do serviço a quem quer seguir. O motivo é um código dele, sem
 * texto livre, e vem vazio quando pode seguir.
 */
public record Admission(String reason) {

  private static final String NO_REASON = "";

  public Admission {
    Objects.requireNonNull(reason, "reason");
  }

  public static Admission admitted() {
    return new Admission(NO_REASON);
  }

  public static Admission denied(String reason) {
    return new Admission(reason);
  }

  public boolean isAdmitted() {
    return reason.isEmpty();
  }
}
