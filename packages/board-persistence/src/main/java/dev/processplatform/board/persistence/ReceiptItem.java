package dev.processplatform.board.persistence;

import java.time.Instant;
import java.util.Map;

import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.outbox.IdempotencyRecord;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O item do recibo da chave de idempotência, com os atributos da lib
 * {@code outbox} ({@link IdempotencyRecord}): o hash do pedido, o desfecho, a
 * imagem do item que o comando gravou (ausente quando ele apagou o recurso) e
 * a expiração, que o TTL do DynamoDB lê.
 */
final class ReceiptItem {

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
  private static final TableSchema<AutomationItem> AUTOMATION_SCHEMA = TableSchema
      .fromBean(AutomationItem.class);

  private ReceiptItem() {
  }

  static Map<String, AttributeValue> of(WorkspaceId workspace,
      CommandContext context, Outcome outcome,
      Map<String, AttributeValue> image, Instant expiresAt) {
    return IdempotencyRecord.item(
        BoardTable.keyOf(BoardTable.receipt(workspace, context.actor(),
            context.idempotencyKey()), BoardTable.RECEIPT_SORT_KEY),
        context.requestHash(), outcome.name(), image, expiresAt);
  }

  /** O recibo ainda não existe ou já venceu, e pode ser gravado. */
  static Expression absentOrExpired(Instant now) {
    return Expression.builder()
        .expression(IdempotencyRecord.ABSENT_OR_EXPIRED)
        .expressionNames(IdempotencyRecord.conditionNames())
        .expressionValues(IdempotencyRecord.conditionValues(now)).build();
  }

  static boolean expired(Map<String, AttributeValue> item, Instant now) {
    return IdempotencyRecord.expired(item, now);
  }

  static Receipt toReceipt(Map<String, AttributeValue> item) {
    Map<String, AttributeValue> result = IdempotencyRecord.result(item);
    Object stored = result == null ? null : resultOf(result);
    return new Receipt(IdempotencyRecord.requestHash(item),
        Outcome.valueOf(IdempotencyRecord.outcome(item)), stored);
  }

  /** O workspace da partição do quadro, que a automação não guarda em si. */
  private static WorkspaceId workspaceOf(Map<String, AttributeValue> image) {
    String partition = image.get("pk").s();
    return new WorkspaceId(partition.substring("WS#".length(),
        partition.indexOf("#BOARD#")));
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
    if (sort.startsWith(BoardTable.AUTOMATION_PREFIX)) {
      return AUTOMATION_SCHEMA.mapToItem(image)
          .toAutomation(workspaceOf(image));
    }
    if (sort.startsWith(BoardTable.BINDING_PREFIX)) {
      return DynamoBindings.BINDING_SCHEMA.mapToItem(image).toBinding();
    }
    if (sort.startsWith(BoardTable.EXECUTION_PREFIX)) {
      return DynamoAutomationExecutions.RUN_SCHEMA.mapToItem(image)
          .toExecution();
    }
    if (sort.startsWith(BoardTable.COLUMN_PREFIX)) {
      return COLUMN_SCHEMA.mapToItem(image).toColumn();
    }
    throw new IllegalStateException(
        "resultado de recibo de um tipo desconhecido: " + sort);
  }
}
