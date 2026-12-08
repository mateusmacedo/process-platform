package dev.playground.board.persistence;

import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.WorkspaceId;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O item do recibo da chave de idempotência: o hash do pedido, o desfecho, a
 * imagem do item que o comando gravou (ausente quando ele apagou o recurso) e
 * a expiração, que o TTL do DynamoDB lê.
 */
final class ReceiptItem {

  static final String EXPIRES_AT = "expiresAt";
  private static final String REQUEST_HASH = "requestHash";
  private static final String OUTCOME = "outcome";
  private static final String RESULT = "result";
  private static final TableSchema<BoardItem> BOARD_SCHEMA = TableSchema
      .fromBean(BoardItem.class);
  private static final TableSchema<ColumnItem> COLUMN_SCHEMA = TableSchema
      .fromBean(ColumnItem.class);
  private static final TableSchema<CardItem> CARD_SCHEMA = TableSchema
      .fromBean(CardItem.class);
  private static final TableSchema<CardTypeItem> TYPE_SCHEMA = TableSchema
      .fromBean(CardTypeItem.class);
  private static final TableSchema<CommentItem> COMMENT_SCHEMA = TableSchema
      .fromBean(CommentItem.class);
  private static final TableSchema<AttachmentItem> ATTACHMENT_SCHEMA = TableSchema
      .fromBean(AttachmentItem.class);

  private ReceiptItem() {
  }

  static Map<String, AttributeValue> of(WorkspaceId workspace,
      CommandContext context, Outcome outcome,
      Map<String, AttributeValue> image, Instant expiresAt) {
    Map<String, AttributeValue> item = new HashMap<>(BoardTable.keyOf(
        BoardTable.receipt(workspace, context.actor(),
            context.idempotencyKey()),
        BoardTable.RECEIPT_SORT_KEY));
    item.put(REQUEST_HASH, AttributeValue.fromS(context.requestHash()));
    item.put(OUTCOME, AttributeValue.fromS(outcome.name()));
    if (image != null) {
      item.put(RESULT, AttributeValue.fromM(image));
    }
    item.put(EXPIRES_AT, epochSeconds(expiresAt));
    return item;
  }

  /**
   * WHY: o TTL do DynamoDB apaga o item expirado com atraso; até lá, o recibo
   * vencido não vale e pode ser regravado.
   */
  static Expression absentOrExpired(Instant now) {
    return Expression.builder()
        .expression("attribute_not_exists(pk) OR #expiresAt <= :now")
        .putExpressionName("#expiresAt", EXPIRES_AT)
        .putExpressionValue(":now", epochSeconds(now)).build();
  }

  static boolean expired(Map<String, AttributeValue> item, Instant now) {
    return Long.parseLong(item.get(EXPIRES_AT).n()) <= now.getEpochSecond();
  }

  static Receipt toReceipt(Map<String, AttributeValue> item) {
    AttributeValue result = item.get(RESULT);
    Object stored = result == null ? null : resultOf(result.m());
    return new Receipt(item.get(REQUEST_HASH).s(),
        Outcome.valueOf(item.get(OUTCOME).s()), stored);
  }

  static AttributeValue epochSeconds(Instant instant) {
    return AttributeValue.fromN(Long.toString(instant.getEpochSecond()));
  }

  private static Object resultOf(Map<String, AttributeValue> image) {
    String sort = image.get("sk").s();
    if (BoardTable.BOARD_SORT_KEY.equals(sort)) {
      return BOARD_SCHEMA.mapToItem(image).toBoard();
    }
    if (BoardTable.CARD_SORT_KEY.equals(sort)) {
      return CARD_SCHEMA.mapToItem(image).toCard();
    }
    if (sort.startsWith(BoardTable.TYPE_PREFIX)) {
      return TYPE_SCHEMA.mapToItem(image).toCardType();
    }
    if (sort.startsWith(BoardTable.COMMENT_PREFIX)) {
      return COMMENT_SCHEMA.mapToItem(image).toComment();
    }
    if (sort.startsWith(BoardTable.ATTACHMENT_PREFIX)) {
      return ATTACHMENT_SCHEMA.mapToItem(image).toAttachment();
    }
    return COLUMN_SCHEMA.mapToItem(image).toColumn();
  }
}
