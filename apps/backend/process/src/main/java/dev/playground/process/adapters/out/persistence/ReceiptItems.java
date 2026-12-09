package dev.playground.process.adapters.out.persistence;

import dev.playground.process.core.domain.model.CommandContext;
import dev.playground.process.core.domain.model.WorkspaceId;
import dev.playground.process.core.domain.port.out.Receipt;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/**
 * O item do recibo da chave de idempotência: o resumo do pedido, a imagem do
 * item que o comando gravou (a definição copiada ou a versão publicada) e a
 * expiração, que o TTL do DynamoDB lê (ADR 0032).
 */
final class ReceiptItems {

  static final String EXPIRES_AT = "expiresAt";
  static final Duration LIFETIME = Duration.ofHours(24);
  private static final String REQUEST_HASH = "requestHash";
  private static final String RESULT = "result";

  private ReceiptItems() {
  }

  /**
   * WHY: o TTL do DynamoDB apaga o item expirado com atraso; até lá, o recibo
   * vencido não vale e pode ser regravado.
   */
  static TransactWriteItem write(String table, WorkspaceId workspace,
      CommandContext context, Map<String, AttributeValue> image,
      Instant now) {
    Map<String, AttributeValue> item = new HashMap<>(ProcessTable.keyOf(
        ProcessTable.receipt(workspace, context.actor(), context.key()),
        ProcessTable.RECEIPT_SORT_KEY));
    item.put(REQUEST_HASH, Attributes.text(context.requestHash()));
    item.put(RESULT, AttributeValue.fromM(image));
    item.put(EXPIRES_AT,
        Attributes.number(now.plus(LIFETIME).getEpochSecond()));
    Put put = Put.builder().tableName(table).item(item)
        .conditionExpression(
            "attribute_not_exists(pk) OR #expiresAt <= :now")
        .expressionAttributeNames(Map.of("#expiresAt", EXPIRES_AT))
        .expressionAttributeValues(
            Map.of(":now", Attributes.number(now.getEpochSecond())))
        .build();
    return TransactWriteItem.builder().put(put).build();
  }

  static boolean expired(Map<String, AttributeValue> item, Instant now) {
    return Attributes.number(item, EXPIRES_AT) <= now.getEpochSecond();
  }

  static Receipt toReceipt(Map<String, AttributeValue> item) {
    Map<String, AttributeValue> image = item.get(RESULT).m();
    boolean isDefinition = ProcessTable.DEFINITION_SORT_KEY
        .equals(Attributes.text(image, "sk"));
    Object result = isDefinition
        ? ProcessItems.summary(image)
        : VersionItems.summary(image);
    return new Receipt(Attributes.text(item, REQUEST_HASH), result);
  }
}
