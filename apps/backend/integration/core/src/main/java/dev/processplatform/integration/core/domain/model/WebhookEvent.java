package dev.processplatform.integration.core.domain.model;

import java.util.Arrays;
import java.util.Optional;

/**
 * Os eventos que uma inscrição pode assinar (ADR 0048). A lista é fechada, e
 * cada item leva o tipo e a versão do esquema, como no envelope da outbox.
 */
public enum WebhookEvent {
  CARD_CREATED("card.created", 1),
  CARD_MOVED("card.moved", 1),
  TASK_DECIDED("task.decided", 1),
  RUN_CLOSED("run.closed", 1);

  private final String type;
  private final int version;

  WebhookEvent(String type, int version) {
    this.type = type;
    this.version = version;
  }

  /** O nome do evento sem a versão, como vai no envelope público. */
  public String type() {
    return type;
  }

  public int version() {
    return version;
  }

  /**
   * O tipo com a versão do esquema, como vem no barramento:
   * {@code card.created.v1}.
   */
  public String value() {
    return type + ".v" + version;
  }

  public static Optional<WebhookEvent> of(String value) {
    return Arrays.stream(values())
        .filter(event -> event.value().equals(value))
        .findFirst();
  }
}
