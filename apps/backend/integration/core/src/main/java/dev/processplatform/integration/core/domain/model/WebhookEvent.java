package dev.processplatform.integration.core.domain.model;

import java.util.Arrays;
import java.util.Optional;

/**
 * Os eventos que uma inscrição pode assinar (ADR 0048). A lista é fechada, e
 * cada item leva o nome público, a versão do esquema e o tipo com que o evento
 * vem no barramento.
 */
public enum WebhookEvent {
  CARD_CREATED("card.created", 1),
  CARD_MOVED("card.moved", 1),
  TASK_DECIDED("task.decided", 1),
  RUN_CLOSED("run.closed", 1),
  /** NOTE: o nome público não diz que quem envia a mensagem é o run. */
  MESSAGE_SENT("message.sent", 1, "run.message-sent");

  private final String type;
  private final int version;
  private final String source;

  WebhookEvent(String type, int version) {
    this(type, version, type);
  }

  WebhookEvent(String type, int version, String source) {
    this.type = type;
    this.version = version;
    this.source = source;
  }

  /** O nome do evento sem a versão, como vai no envelope público. */
  public String type() {
    return type;
  }

  public int version() {
    return version;
  }

  /**
   * O nome público com a versão do esquema, como a inscrição o assina:
   * {@code card.created.v1}.
   */
  public String value() {
    return type + ".v" + version;
  }

  /** O evento que uma inscrição assina, pelo {@link #value}. */
  public static Optional<WebhookEvent> of(String value) {
    return Arrays.stream(values())
        .filter(event -> event.value().equals(value))
        .findFirst();
  }

  /**
   * O evento que chega do barramento, pelo tipo com a versão do esquema:
   * {@code run.message-sent.v1}.
   */
  public static Optional<WebhookEvent> ofBusType(String busType) {
    return Arrays.stream(values())
        .filter(event -> busType.equals(event.source + ".v" + event.version))
        .findFirst();
  }
}
