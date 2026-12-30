package dev.processplatform.process.adapters.out.persistence;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import dev.processplatform.idempotency.Receipt;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/**
 * O item do recibo da chave de idempotência: os resumos do pedido, a imagem do
 * item que o comando gravou, o tipo dela e a expiração, que o TTL do DynamoDB lê
 * (ADR 0032). A imagem da conexão é a do item, sem o segredo.
 */
final class ReceiptItems {

  static final String EXPIRES_AT = "expiresAt";
  static final Duration LIFETIME = Duration.ofHours(24);
  private static final String REQUEST_HASH = "requestHash";
  private static final String BODY_HASH = "bodyHash";
  private static final String KIND = "kind";
  private static final String RESULT = "result";
  private static final String DEFINITION = "definition";
  private static final String VERSION = "version";
  private static final String CONNECTION = "connection";
  private static final String PARTNER = "partner";
  private static final String SAMPLE_SET = "sampleSet";
  private static final String EMPTY = "empty";

  private ReceiptItems() {
  }

  /**
   * WHY: o TTL do DynamoDB apaga o item expirado com atraso; até lá, o recibo
   * vencido não vale e pode ser regravado.
   *
   * <p>
   * WHY: {@code requestHash} fica no formato antigo (método e caminho), que o
   * código anterior lê, e o resumo com o corpo vai em {@code bodyHash}.
   *
   * <p>
   * NOTE: a imagem vazia é a do comando sem resposta.
   */
  static TransactWriteItem write(String table, WorkspaceId workspace,
      CommandContext context, Map<String, AttributeValue> image,
      Instant now) {
    Map<String, AttributeValue> item = new HashMap<>(ProcessTable.keyOf(
        ProcessTable.receipt(workspace, context.actor(), context.key()),
        ProcessTable.RECEIPT_SORT_KEY));
    item.put(REQUEST_HASH, Attributes.text(context.pathHash()));
    item.put(BODY_HASH, Attributes.text(context.requestHash()));
    item.put(KIND, Attributes.text(kindOf(image)));
    item.put(RESULT, AttributeValue.fromM(image));
    item.put(EXPIRES_AT,
        Attributes.number(now.plus(LIFETIME).getEpochSecond()));
    return TransactWriteItem.builder()
        .put(put -> put.tableName(table).item(item)
            .conditionExpression(
                "attribute_not_exists(pk) OR #expiresAt <= :now")
            .expressionAttributeNames(Map.of("#expiresAt", EXPIRES_AT))
            .expressionAttributeValues(
                Map.of(":now", Attributes.number(now.getEpochSecond()))))
        .build();
  }

  static boolean expired(Map<String, AttributeValue> item, Instant now) {
    return Attributes.number(item, EXPIRES_AT) <= now.getEpochSecond();
  }

  /** NOTE: o recibo anterior não tem {@code bodyHash} nem {@code kind}. */
  static Receipt toReceipt(Map<String, AttributeValue> item) {
    Map<String, AttributeValue> image = item.get(RESULT).m();
    String hash = item.containsKey(BODY_HASH)
        ? Attributes.text(item, BODY_HASH)
        : Attributes.text(item, REQUEST_HASH);
    String kind = item.containsKey(KIND)
        ? Attributes.text(item, KIND)
        : kindOf(image);
    return new Receipt(hash, resultOf(kind, image));
  }

  private static String kindOf(Map<String, AttributeValue> image) {
    if (image.isEmpty()) {
      return EMPTY;
    }
    String sortKey = Attributes.text(image, "sk");
    if (sortKey.startsWith(ProcessTable.SAMPLE_SET_PREFIX)) {
      return SAMPLE_SET;
    }
    return switch (sortKey) {
      case ProcessTable.DEFINITION_SORT_KEY -> DEFINITION;
      case ProcessTable.CONNECTION_SORT_KEY -> CONNECTION;
      case ProcessTable.PARTNER_SORT_KEY -> PARTNER;
      default -> VERSION;
    };
  }

  private static Object resultOf(String kind,
      Map<String, AttributeValue> image) {
    return switch (kind) {
      case DEFINITION -> ProcessItems.summary(image);
      case VERSION -> VersionItems.summary(image);
      case CONNECTION -> ConnectionItems.connection(image);
      case PARTNER -> PartnerItems.partner(image);
      case SAMPLE_SET -> SampleSetItems.toSet(image);
      case EMPTY -> Boolean.TRUE;
      default -> throw new IllegalStateException(
          "tipo de recibo desconhecido no item gravado: " + kind);
    };
  }
}
