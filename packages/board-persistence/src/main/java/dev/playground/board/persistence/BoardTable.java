package dev.playground.board.persistence;

import dev.playground.board.core.domain.model.Actor;
import dev.playground.board.core.domain.model.AttachmentId;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.CardTypeId;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.CommentId;
import dev.playground.board.core.domain.model.IdempotencyKey;
import dev.playground.board.core.domain.model.Position;
import dev.playground.board.core.domain.model.WorkspaceId;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.ConditionCheck;
import software.amazon.awssdk.services.dynamodb.model.Delete;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: uma tabela só, com toda chave começando pelo workspace (ADR 0033). O
 * quadro fica em {@code WS#<ws>#BOARD#<id>} / {@code BOARD}, na partição que
 * também guarda as colunas ({@code COLUMN#<id>}) e os tipos de cartão
 * ({@code TYPE#<id>}). O nome reservado fica em
 * {@code WS#<ws>#BOARDNAME#<nome comparável>} / {@code NAME}, gravado na mesma
 * transação que o quadro, para dois quadros nunca terem o mesmo nome. O índice
 * {@code gsi2} lista os quadros do workspace, sob {@code WS#<ws>#BOARDS} e
 * ordenados por {@code NAME#<nome comparável>#<id>}. O cartão tem a partição
 * dele, {@code WS#<ws>#CARD#<id>} / {@code CARD}, e o índice {@code gsi1} lista
 * os cartões de uma coluna, sob {@code WS#<ws>#BOARD#<id>#COLUMN#<id>} e
 * ordenados por {@code <posição>#<id>}. O recibo da chave de idempotência
 * fica em {@code WS#<ws>#IDEMPOTENCY#<autor>#<chave>} / {@code RECEIPT}, cada
 * evento da outbox em {@code WS#<ws>#OUTBOX#<eventId>} / {@code EVENT}, fora da
 * partição do agregado, que a exclusão do quadro apaga inteira, e o histórico
 * e os comentários do cartão na partição dele, em
 * {@code ACTIVITY#<instante>#<eventId>} e
 * {@code COMMENT#<criadoEm>#<commentId>}.
 */
final class BoardTable {

  static final String BY_NAME_INDEX = "gsi2";
  static final String BY_COLUMN_INDEX = "gsi1";
  static final String BOARD = "BOARD";
  static final String NAME = "NAME";
  static final String NAME_PREFIX = "NAME#";
  static final String COLUMN_PREFIX = "COLUMN#";
  static final String TYPE_PREFIX = "TYPE#";
  static final String CARD = "CARD";
  static final String RECEIPT = "RECEIPT";
  static final String EVENT = "EVENT";
  static final String ACTIVITY_PREFIX = "ACTIVITY#";
  static final String COMMENT_PREFIX = "COMMENT#";
  static final String ATTACHMENT_PREFIX = "ATTACHMENT#";
  static final String CHILD_PREFIX = "CHILD#";
  static final Expression ABSENT = Expression.builder()
      .expression("attribute_not_exists(pk)").build();
  private static final String CONDITION_FAILED = "ConditionalCheckFailed";
  private static final String TRANSACTION_CONFLICT = "TransactionConflict";

  /**
   * WHY: as chaves do histórico e dos comentários ordenam como texto; com
   * largura fixa, a ordem do texto é a do tempo (o {@code Instant.toString}
   * encurta as frações).
   */
  private static final DateTimeFormatter SORTABLE = DateTimeFormatter
      .ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSSSSS'Z'")
      .withZone(ZoneOffset.UTC);

  private BoardTable() {
  }

  static String board(WorkspaceId workspace, BoardId id) {
    return "WS#" + workspace.value() + "#BOARD#" + id.value();
  }

  static String boardName(WorkspaceId workspace, String nameKey) {
    return "WS#" + workspace.value() + "#BOARDNAME#" + nameKey;
  }

  static String column(ColumnId id) {
    return COLUMN_PREFIX + id.value();
  }

  static String cardType(CardTypeId id) {
    return TYPE_PREFIX + id.value();
  }

  static String card(WorkspaceId workspace, CardId id) {
    return "WS#" + workspace.value() + "#CARD#" + id.value();
  }

  static String cardsOf(WorkspaceId workspace, BoardId board,
      ColumnId column) {
    return board(workspace, board) + "#" + column(column);
  }

  /**
   * WHY: a posição ordena como texto; o id no fim desempata e deixa a chave
   * única no índice.
   */
  static String cardInColumn(Position position, CardId id) {
    return position.value() + "#" + id.value();
  }

  /** O arquivo do quadro no índice {@code gsi1}, ao lado das colunas. */
  static String archiveOf(WorkspaceId workspace, BoardId board) {
    return board(workspace, board) + "#ARCHIVE";
  }

  /**
   * WHY: o instante em largura fixa ordena o arquivo como texto; o id no fim
   * desempata e deixa a chave única no índice.
   */
  static String archivedAt(Instant at, CardId id) {
    return sortable(at) + "#" + id.value();
  }

  static String child(CardId id) {
    return CHILD_PREFIX + id.value();
  }

  static String sortable(Instant instant) {
    return SORTABLE.format(instant);
  }

  /**
   * NOTE: o instante vem antes do {@code eventId}, para a faixa do histórico
   * ordenar pelo tempo e, no mesmo instante, pelo {@code eventId}.
   */
  static String activity(Instant occurredAt, String eventId) {
    return ACTIVITY_PREFIX + sortable(occurredAt) + "#" + eventId;
  }

  static String comment(Instant createdAt, CommentId id) {
    return COMMENT_PREFIX + sortable(createdAt) + "#" + id.value();
  }

  static String attachment(AttachmentId id) {
    return ATTACHMENT_PREFIX + id.value();
  }

  static String receipt(WorkspaceId workspace, Actor actor,
      IdempotencyKey key) {
    return "WS#" + workspace.value() + "#IDEMPOTENCY#" + actor.value() + "#"
        + key.value();
  }

  static String outbox(WorkspaceId workspace, String eventId) {
    return "WS#" + workspace.value() + "#OUTBOX#" + eventId;
  }

  static Map<String, AttributeValue> keyOf(String partition, String sort) {
    return Map.of("pk", AttributeValue.fromS(partition), "sk",
        AttributeValue.fromS(sort));
  }

  static String boards(WorkspaceId workspace) {
    return "WS#" + workspace.value() + "#BOARDS";
  }

  /**
   * WHY: a ordenação do índice é a da chave; com o nome comparável, a lista
   * sai por nome sem contar maiúsculas e acentos, e o id no fim desempata.
   */
  static String boardByName(String nameKey, BoardId id) {
    return NAME_PREFIX + nameKey + "#" + id.value();
  }

  static Key key(String partition, String sort) {
    return Key.builder().partitionValue(partition).sortValue(sort).build();
  }

  static Key partition(String partition) {
    return Key.builder().partitionValue(partition).build();
  }

  static Expression revisionIs(long revision) {
    return Expression.builder().expression("#revision = :revision")
        .putExpressionName("#revision", "revision")
        .putExpressionValue(":revision",
            AttributeValue.fromN(Long.toString(revision)))
        .build();
  }

  static Expression unchangedAndEmpty(long revision) {
    return Expression.builder()
        .expression("#revision = :revision AND #cardCount = :none")
        .putExpressionName("#revision", "revision")
        .putExpressionName("#cardCount", "cardCount")
        .putExpressionValue(":revision",
            AttributeValue.fromN(Long.toString(revision)))
        .putExpressionValue(":none", AttributeValue.fromN("0"))
        .build();
  }

  static Expression unchangedAndUnoccupied(long revision) {
    return Expression.builder()
        .expression("#revision = :revision AND #occupancy = :none")
        .putExpressionName("#revision", "revision")
        .putExpressionName("#occupancy", "occupancy")
        .putExpressionValue(":revision",
            AttributeValue.fromN(Long.toString(revision)))
        .putExpressionValue(":none", AttributeValue.fromN("0"))
        .build();
  }

  /**
   * NOTE: a condição de item ausente não tem nomes nem valores; o mapa nulo não
   * vai no pedido, porque o DynamoDB recusaria um mapa vazio. Sem condição, o
   * item é gravado como vier.
   */
  static TransactWriteItem put(String table, Map<String, AttributeValue> item,
      Expression condition) {
    Put.Builder put = Put.builder().tableName(table).item(item);
    if (condition != null) {
      put.conditionExpression(condition.expression())
          .expressionAttributeNames(condition.expressionNames())
          .expressionAttributeValues(condition.expressionValues());
    }
    return TransactWriteItem.builder().put(put.build()).build();
  }

  static TransactWriteItem delete(String table, Map<String, AttributeValue> key,
      Expression condition) {
    Delete.Builder delete = Delete.builder().tableName(table).key(key);
    if (condition != null) {
      delete.conditionExpression(condition.expression())
          .expressionAttributeNames(condition.expressionNames())
          .expressionAttributeValues(condition.expressionValues());
    }
    return TransactWriteItem.builder().delete(delete.build()).build();
  }

  /** Confere a condição no item, sem gravá-lo. */
  static TransactWriteItem check(String table, Map<String, AttributeValue> key,
      Expression condition) {
    return TransactWriteItem.builder().conditionCheck(ConditionCheck.builder()
        .tableName(table).key(key).conditionExpression(condition.expression())
        .expressionAttributeNames(condition.expressionNames())
        .expressionAttributeValues(condition.expressionValues()).build())
        .build();
  }

  /** Se a condição da ação {@code index} da transação foi a que falhou. */
  static boolean refusedAt(TransactionCanceledException canceled, int index) {
    List<CancellationReason> reasons = canceled.cancellationReasons();
    return index < reasons.size()
        && CONDITION_FAILED.equals(reasons.get(index).code());
  }

  /**
   * Se outra transação em curso disputou algum item desta: o DynamoDB da AWS
   * cancela com {@code TransactionConflict} quando a outra ainda não
   * terminou, sem ter conferido a condição.
   */
  static boolean disputed(TransactionCanceledException canceled) {
    for (CancellationReason reason : canceled.cancellationReasons()) {
      if (TRANSACTION_CONFLICT.equals(reason.code())) {
        return true;
      }
    }
    return false;
  }
}
