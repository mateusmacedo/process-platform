package dev.processplatform.integration.core.domain.model;

/**
 * O corpo do envio, o envelope público {@code integration.webhook-event.v1}
 * (ADR 0048): o {@code id} é o {@code webhook-id} da entrega, e vêm o tipo do
 * envelope, o evento e a versão dele, o instante do fato, o workspace e os
 * dados do evento de origem.
 *
 * <p>
 * WHY: a assinatura cobre o corpo exato. Os campos saem sempre na mesma ordem,
 * sem espaço, e o texto dos dados é o que a entrega guardou, então cada
 * tentativa envia e assina os mesmos bytes.
 */
public final class WebhookPayload {

  /**
   * O nome do esquema público do envelope, que o contrato em
   * {@code packages/contracts} confere; o tipo do evento vai no campo
   * {@code event}.
   */
  public static final String ENVELOPE_TYPE = "integration.webhook-event.v1";

  private WebhookPayload() {
  }

  public static String render(WebhookDelivery delivery) {
    WebhookEvent event = delivery.eventType();
    return "{\"id\":" + quote(delivery.id().value())
        + ",\"type\":" + quote(ENVELOPE_TYPE)
        + ",\"event\":" + quote(event.type())
        + ",\"version\":" + event.version()
        + ",\"occurredAt\":" + quote(delivery.occurredAt().toString())
        + ",\"workspaceId\":" + quote(delivery.workspace().value())
        + ",\"data\":" + delivery.data()
        + "}";
  }

  /**
   * Escreve o texto como string JSON. O núcleo não traz biblioteca de JSON; os
   * valores que entram aqui são identificadores e instantes, e o texto dos
   * dados já é JSON.
   */
  static String quote(String value) {
    StringBuilder quoted = new StringBuilder(value.length() + 2).append('"');
    for (char c : value.toCharArray()) {
      if (c == '"' || c == '\\') {
        quoted.append('\\').append(c);
      } else if (c < 0x20) {
        quoted.append(String.format("\\u%04x", (int) c));
      } else {
        quoted.append(c);
      }
    }
    return quoted.append('"').toString();
  }
}
