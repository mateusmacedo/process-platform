package dev.processplatform.assistance.core.domain.model;

import java.util.Optional;

/**
 * Por que o serviço barrou o laço. {@link #value()} é o motivo que a lib de
 * inferência devolve no relatório, e {@link #failure()} é o motivo com que a
 * sugestão falha, quando barrar é falhar.
 */
public enum GateReason {
  ASSISTANCE_DISABLED("assistance_disabled",
      SuggestionFailure.ASSISTANCE_DISABLED),
  PERMISSION_REVOKED("permission_revoked",
      SuggestionFailure.PERMISSION_REVOKED),
  WORKSPACE_DELETED("workspace_deleted",
      SuggestionFailure.WORKSPACE_DELETED),
  ACCESS_UNAVAILABLE("access_unavailable",
      SuggestionFailure.ACCESS_UNAVAILABLE),
  SPEND_LIMIT_REACHED("spend_limit_reached",
      SuggestionFailure.SPEND_LIMIT_REACHED),
  CONTEXT_TOO_LARGE("context_too_large",
      SuggestionFailure.CONTEXT_TOO_LARGE),
  TIMED_OUT("timed_out", SuggestionFailure.TIMED_OUT),
  STOP_REQUESTED("stop_requested", null),
  ENDED_ELSEWHERE("ended_elsewhere", null),
  LEASE_LOST("lease_lost", null);

  private final String value;
  private final SuggestionFailure failure;

  GateReason(String value, SuggestionFailure failure) {
    this.value = value;
    this.failure = failure;
  }

  public String value() {
    return value;
  }

  /** A razão que o laço devolve no relatório, pelo código dela. */
  public static GateReason of(String value) {
    for (GateReason reason : values()) {
      if (reason.value.equals(value)) {
        return reason;
      }
    }
    throw new IllegalArgumentException("razão desconhecida: " + value);
  }

  public Optional<SuggestionFailure> failure() {
    return Optional.ofNullable(failure);
  }
}
