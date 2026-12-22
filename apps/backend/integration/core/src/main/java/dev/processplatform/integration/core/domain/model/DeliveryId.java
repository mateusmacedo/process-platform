package dev.processplatform.integration.core.domain.model;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

/**
 * O identificador estável de uma entrega, que vai no {@code webhook-id}.
 *
 * <p>
 * WHY: o prefixo é o instante em milissegundos com largura fixa, então a ordem
 * de leitura da chave é a ordem de criação. A listagem lê na ordem decrescente
 * (das mais novas), e o reenvio acha a entrega pelo id, sem o instante.
 */
public record DeliveryId(String value) {

  static final int TIME_DIGITS = 13;

  public DeliveryId {
    value = Identifier.of(value, "a entrega");
  }

  /** Um id novo para a entrega criada no instante dado. */
  public static DeliveryId issue(Instant createdAt) {
    return new DeliveryId(timePrefix(createdAt) + "-"
        + UUID.randomUUID().toString().replace("-", ""));
  }

  /**
   * O id da entrega de um evento a uma inscrição. Sempre o mesmo para o mesmo
   * par, e o prefixo é o instante do fato, não o da chegada.
   *
   * <p>
   * WHY: o fan-out pode receber o mesmo evento duas vezes da fila. Com o id
   * derivado do par, a segunda gravação encontra a primeira pela chave e não
   * cria outra entrega, sem precisar de uma tabela de controle.
   */
  public static DeliveryId forEvent(Instant occurredAt, WebhookId webhook,
      String eventId) {
    String seed = webhook.value() + ":" + eventId;
    return new DeliveryId(timePrefix(occurredAt) + "-" + UUID.nameUUIDFromBytes(
        seed.getBytes(StandardCharsets.UTF_8)).toString().replace("-", ""));
  }

  private static String timePrefix(Instant instant) {
    return String.format("%0" + TIME_DIGITS + "d", instant.toEpochMilli());
  }
}
