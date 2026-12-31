package dev.processplatform.access.core.domain.model;

/**
 * Se a supervisora de um agente ainda pode responder por ele. É calculada na
 * leitura, a partir do vínculo e da conta, e nunca é guardada.
 */
public enum SupervisorStatus {

  ACTIVE("active"),
  PENDING("pending"),
  INACTIVE("inactive"),
  ABSENT("absent");

  private final String code;

  SupervisorStatus(String code) {
    this.code = code;
  }

  /** NOTE: o vínculo e a pessoa são {@code null} quando não existem. */
  public static SupervisorStatus of(Membership membership, Person person) {
    if (membership == null) {
      return ABSENT;
    }
    if (membership.pending()) {
      return PENDING;
    }
    if (person == null || !person.active()) {
      return INACTIVE;
    }
    return ACTIVE;
  }

  public String code() {
    return code;
  }

  public boolean canSupervise() {
    return this == ACTIVE;
  }
}
