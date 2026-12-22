package dev.processplatform.integration.persistence;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;

import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.SenderKey;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Put;

/**
 * As chaves da tabela do {@code integration} (ADR 0032, ADR 0048). Toda chave
 * começa pelo workspace (ADR 0033); a das entregas leva também a inscrição,
 * para
 * a listagem ler só a partição dela.
 */
final class IntegrationTable {

  static final String PARTITION = "pk";
  static final String SORT = "sk";
  static final String SCHEDULE_INDEX = "gsi1";
  static final String SCHEDULE_PARTITION = "gsi1pk";
  static final String SCHEDULE_SORT = "gsi1sk";
  static final String SCHEDULE_VALUE = "DELIVERY";
  static final String TTL = "expiresAt";
  static final String SUBSCRIPTION_PREFIX = "SUB#";
  static final String DELIVERY_PREFIX = "DLV#";
  static final String COUNTER_SORT = "COUNT#webhooks";
  static final Duration DELIVERY_RETENTION = Duration.ofDays(14);
  static final String INBOUND_PREFIX = "IN#";
  static final String RECEPTION_PREFIX = "REC#";
  static final String INBOUND_COUNTER_SORT = "COUNT#inbound";
  static final Duration RECEPTION_RETENTION = Duration.ofDays(7);
  static final String ACCEPTANCE_PREFIX = "KEY#";
  /** WHY: a mesma janela da outbox, para a chave e a mensagem vencerem juntas. */
  static final Duration ACCEPTANCE_RETENTION = Duration.ofDays(7);

  private static final DateTimeFormatter INSTANT = DateTimeFormatter
      .ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);

  private IntegrationTable() {
  }

  static String workspacePartition(WorkspaceId workspace) {
    return "WS#" + workspace.value();
  }

  /**
   * WHY: a partição da entrega leva a inscrição, para a listagem não ler as
   * outras.
   */
  static String deliveryPartition(WorkspaceId workspace, WebhookId webhook) {
    return workspacePartition(workspace) + "#SUB#" + webhook.value();
  }

  static String subscriptionSort(WebhookId webhook) {
    return SUBSCRIPTION_PREFIX + webhook.value();
  }

  static String deliverySort(DeliveryId delivery) {
    return DELIVERY_PREFIX + delivery.value();
  }

  static String receiptSort(PersonId actor, IdempotencyKey key) {
    return "RCPT#" + actor.value() + "#" + key.value();
  }

  /** O instante em texto de largura fixa, em UTC, que ordena como o tempo. */
  static String inboundSort(IntegrationId integration) {
    return INBOUND_PREFIX + integration.value();
  }

  /**
   * WHY: as recepções ficam numa partição própria, para a leitura não pegar a
   * integração.
   */
  static String receptionPartition(WorkspaceId workspace,
      IntegrationId integration) {
    return workspacePartition(workspace) + "#IN#" + integration.value();
  }

  /** A ordem vem do instante em milissegundos, com largura fixa. */
  static String receptionSort(Instant receivedAt, String id) {
    return RECEPTION_PREFIX + String.format("%013d", receivedAt.toEpochMilli())
        + "-" + id;
  }

  /**
   * A chave do remetente na partição da integração, para a repetição achar o
   * recibo.
   */
  static String acceptanceSort(SenderKey senderKey) {
    return ACCEPTANCE_PREFIX + senderKey.value();
  }

  static String instant(Instant instant) {
    return INSTANT.format(instant);
  }

  static Map<String, AttributeValue> key(String partition, String sort) {
    return Map.of(PARTITION, text(partition), SORT, text(sort));
  }

  static AttributeValue text(String value) {
    return AttributeValue.builder().s(value).build();
  }

  static AttributeValue number(long value) {
    return AttributeValue.builder().n(Long.toString(value)).build();
  }

  /**
   * WHY: o recibo vencido não bloqueia a chave reusada, mesmo antes de o TTL
   * apagá-lo (ADR 0032). O instante da gravação é o da criação do recibo.
   */
  static Put receiptPut(String table, IdempotencyReceipt receipt) {
    long recordedAt = receipt.expiresAt().minus(IdempotencyReceipt.RETENTION)
        .getEpochSecond();
    return Put.builder().tableName(table).item(WebhookItems.receipt(receipt))
        .conditionExpression("attribute_not_exists(pk) OR #expiresAt <= :now")
        .expressionAttributeNames(Map.of("#expiresAt", TTL))
        .expressionAttributeValues(Map.of(":now", number(recordedAt)))
        .build();
  }
}
