package dev.processplatform.board.persistence;

import dev.processplatform.board.core.domain.model.Revision;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Map;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.AttachmentId;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommentId;
import dev.processplatform.board.core.domain.model.EventStartClaim;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.OccurrenceWait;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.TaskId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/**
 * NOTE: uma tabela só, com toda chave começando pelo workspace (ADR 0033). O
 * quadro fica em {@code WS#<ws>#BOARD#<id>} / {@code BOARD}, na partição que
 * também guarda as colunas ({@code COLUMN#<id>}), os tipos de cartão
 * ({@code TYPE#<id>}) e os vínculos ({@code BINDING#<chave>}, a versão em uso,
 * e {@code BINDINGVERSION#<chave>#<versão>}, cada versão). O nome reservado
 * fica em
 * {@code WS#<ws>#BOARDNAME#<nome comparável>} / {@code NAME}, gravado na mesma
 * transação que o quadro, para dois quadros nunca terem o mesmo nome. O índice
 * {@code gsi2} lista os quadros do workspace, sob {@code WS#<ws>#BOARDS} e
 * ordenados por {@code NAME#<nome comparável>#<id>}. O cartão tem a partição
 * dele, {@code WS#<ws>#CARD#<id>} / {@code CARD}, e o índice {@code gsi1} lista
 * os cartões de uma coluna, sob {@code WS#<ws>#BOARD#<id>#COLUMN#<id>} e
 * ordenados por {@code <posição>#<id>}. O recibo da chave de idempotência
 * fica em {@code WS#<ws>#IDEMPOTENCY#<autor>#<chave>} / {@code RECEIPT}, cada
 * evento da outbox em {@code WS#<ws>#OUTBOX#<eventId>} / {@code EVENT} (o item
 * da lib {@code outbox}, com o índice esparso {@code gsi3} da mensagem que
 * espera publicação), fora da partição do agregado, que a exclusão do quadro
 * apaga inteira, e o histórico
 * e os comentários do cartão na partição dele, em
 * {@code ACTIVITY#<instante>#<eventId>} e
 * {@code COMMENT#<criadoEm>#<commentId>}. A fila de espera por vaga de uma
 * coluna fica na partição do quadro, em
 * {@code WAIT#<columnId>#<chegada>#<cardId>} ({@link WaitItem}), e o índice
 * {@code gsi2} a lista para o reconciliador, sob
 * {@code WS#<ws>#CAPACITYWAITS}, ao lado dos quadros do workspace. O que um
 * vínculo por evento segura no workspace fica em
 * {@code WS#<ws>#EVENTSTART#<PROCESS ou MESSAGE>#<nome>} / {@code OWNER}
 * ({@link EventStartItem}). As ocorrências dos vínculos por evento têm a
 * partição delas, {@code WS#<ws>#BOARD#<id>#OCCURRENCES}, fora da do quadro,
 * porque a fila não tem teto e a exclusão do quadro apaga a partição dele numa
 * transação só: a que espera vaga em
 * {@code WAIT#<columnId>#<chegada>#<resumo da ocorrência>}
 * ({@link OccurrenceWaitItem}), que o {@code gsi2} lista sob
 * {@code WS#<ws>#OCCURRENCEWAITS}, e a contagem das recusadas em
 * {@code REFUSED#<chave do vínculo>#<código>}.
 */
final class BoardTable {

  static final String BY_NAME_INDEX = "gsi2";
  static final String BY_COLUMN_INDEX = "gsi1";
  static final String SCHEDULE_INDEX = "gsi6";
  /**
   * WHY: o índice das agendas é esparso: só a automação agendada e ligada tem
   * a partição, e a ordenação é o próximo disparo em segundos.
   */
  static final String SCHEDULE_PARTITION = "SCHEDULE";
  static final String BOARD_SORT_KEY = "BOARD";
  static final String NAME = "NAME";
  static final String NAME_PREFIX = "NAME#";
  static final String COLUMN_PREFIX = "COLUMN#";
  static final String TYPE_PREFIX = "TYPE#";
  static final String CARD_SORT_KEY = "CARD";
  static final String RECEIPT_SORT_KEY = "RECEIPT";
  static final String ACTIVITY_PREFIX = "ACTIVITY#";
  static final String COMMENT_PREFIX = "COMMENT#";
  static final String ATTACHMENT_PREFIX = "ATTACHMENT#";
  static final String CHILD_PREFIX = "CHILD#";
  static final String BINDING_PREFIX = "BINDING#";
  static final String BINDING_VERSION_PREFIX = "BINDINGVERSION#";
  static final String BINDING_GENERATION_SORT_KEY = "BINDINGGENERATION";
  static final String DELEGATION_SORT_KEY = "DELEGATION";
  static final String OWNER_SORT_KEY = "OWNER";
  static final String WAIT_PREFIX = "WAIT#";
  static final String OCCURRENCE_PREFIX = "OCCURRENCE#";
  static final String REFUSED_PREFIX = "REFUSED#";
  static final String AUTOMATION_PREFIX = "AUTOMATION#";
  static final String EXECUTION_PREFIX = "AUTORUN#";
  static final Expression ABSENT = Expression.builder()
      .expression("attribute_not_exists(pk)").build();
  static final Expression PRESENT = Expression.builder()
      .expression("attribute_exists(pk)").build();

  /**
   * WHY: as chaves do histórico e dos comentários ordenam como texto; com
   * largura fixa, a ordem do texto é a do tempo (o {@code Instant.toString}
   * encurta as frações).
   */
  private static final DateTimeFormatter SORTABLE = DateTimeFormatter
      .ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSSSSS'Z'")
      .withZone(ZoneOffset.UTC);
  private static final DateTimeFormatter FIRE_AT = DateTimeFormatter
      .ofPattern("uuuu-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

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

  static String automation(AutomationId id) {
    return AUTOMATION_PREFIX + id.value();
  }

  static String execution(AutomationId automation, String eventId) {
    return EXECUTION_PREFIX + automation.value() + "#" + eventId;
  }

  static String executionsOf(AutomationId automation) {
    return EXECUTION_PREFIX + automation.value() + "#";
  }

  static String binding(BindingKey key) {
    return BINDING_PREFIX + key.value();
  }

  /** NOTE: a versão em largura fixa ordena as versões como texto. */
  static String bindingVersion(BindingKey key, int version) {
    return BINDING_VERSION_PREFIX + key.value() + "#"
        + String.format(Locale.ROOT, "%010d", version);
  }

  /** O começo das chaves da fila de espera da coluna. */
  static String waitsIn(ColumnId column) {
    return WAIT_PREFIX + column.value() + "#";
  }

  /**
   * WHY: a chegada em largura fixa ordena a fila como texto, a mais antiga
   * primeiro; o id do cartão desempata e deixa a chave única.
   */
  static String wait(ColumnId column, Instant since, CardId card) {
    return waitsIn(column) + sortable(since) + "#" + card.value();
  }

  static String capacityWaits(WorkspaceId workspace) {
    return "WS#" + workspace.value() + "#CAPACITYWAITS";
  }

  /** A espera no índice {@code gsi2}, pela chegada. */
  static String waitByArrival(Instant since, CardId card) {
    return WAIT_PREFIX + sortable(since) + "#" + card.value();
  }

  static String occurrences(WorkspaceId workspace, BoardId board) {
    return board(workspace, board) + "#OCCURRENCES";
  }

  static String waiting(OccurrenceWait wait) {
    return waitsIn(wait.column()) + arrival(wait);
  }

  static String occurrenceWaits(WorkspaceId workspace) {
    return "WS#" + workspace.value() + "#OCCURRENCEWAITS";
  }

  /**
   * WHY: o prefixo não é o das esperas dos cartões, porque a lista delas lê o
   * mesmo índice inteiro e filtra por ele.
   */
  static String waitingByArrival(OccurrenceWait wait) {
    return OCCURRENCE_PREFIX + arrival(wait);
  }

  private static String arrival(OccurrenceWait wait) {
    return sortable(wait.since()) + "#"
        + wait.request().occurrence().digest();
  }

  static String refused(BindingKey key, String code) {
    return REFUSED_PREFIX + key.value() + "#" + code;
  }

  static String delegation(WorkspaceId workspace, TaskId task) {
    return "WS#" + workspace.value() + "#TASK#" + task.value();
  }

  static String eventStart(WorkspaceId workspace, EventStartClaim claim) {
    return "WS#" + workspace.value() + "#EVENTSTART#" + claim.subject().name()
        + "#" + claim.name();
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

  /**
   * WHY: largura fixa de segundos, para que a comparação {@code <=} do índice
   * das agendas seja a do tempo; o {@code Instant.toString} varia na fração.
   */
  static String fireAt(Instant instant) {
    return FIRE_AT.format(instant.truncatedTo(ChronoUnit.SECONDS));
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
    return revisionCondition("#revision = :revision", revision).build();
  }

  static Expression unchangedAndEmpty(long revision) {
    return revisionCondition("#revision = :revision AND #cardCount = :none",
        revision).putExpressionName("#cardCount", "cardCount")
        .putExpressionValue(":none", AttributeValue.fromN("0"))
        .build();
  }

  static Expression unchangedAndUnoccupied(long revision) {
    return revisionCondition("#revision = :revision AND #occupancy = :none",
        revision).putExpressionName("#occupancy", "occupancy")
        .putExpressionValue(":none", AttributeValue.fromN("0"))
        .build();
  }

  /**
   * Uma condição sobre a revisão do item, com o nome {@code #revision} e o
   * valor {@code :revision} já ligados; quem chama acrescenta o resto.
   */
  static Expression.Builder revisionCondition(String expression,
      long revision) {
    return Expression.builder().expression(expression)
        .putExpressionName("#revision", "revision")
        .putExpressionValue(":revision",
            AttributeValue.fromN(Long.toString(revision)));
  }

  /**
   * NOTE: a condição de item ausente não tem nomes nem valores; o mapa nulo não
   * vai no pedido, porque o DynamoDB recusaria um mapa vazio. Sem condição, o
   * item é gravado como vier.
   */
  static TransactWriteItem put(String table, Map<String, AttributeValue> item,
      Expression condition) {
    return TransactWriteItem.builder().put(put -> {
      put.tableName(table).item(item);
      if (condition != null) {
        put.conditionExpression(condition.expression())
            .expressionAttributeNames(condition.expressionNames())
            .expressionAttributeValues(condition.expressionValues());
      }
    }).build();
  }

  static TransactWriteItem delete(String table, Map<String, AttributeValue> key,
      Expression condition) {
    return TransactWriteItem.builder().delete(delete -> {
      delete.tableName(table).key(key);
      if (condition != null) {
        delete.conditionExpression(condition.expression())
            .expressionAttributeNames(condition.expressionNames())
            .expressionAttributeValues(condition.expressionValues());
      }
    }).build();
  }

  /** A geração dos vínculos do quadro ainda é a lida. */
  static TransactWriteItem bindingsUnchanged(String table,
      WorkspaceId workspace, BoardId board, Revision read) {
    Expression unchanged = read.equals(Revision.unsaved())
        ? ABSENT
        : revisionIs(read.value());
    return check(table, keyOf(board(workspace, board),
        BINDING_GENERATION_SORT_KEY), unchanged);
  }

  /** Conta mais uma ativação de vínculo no quadro. */
  static TransactWriteItem bindingsAdvanced(String table,
      WorkspaceId workspace, BoardId board) {
    return TransactWriteItem.builder()
        .update(update -> update.tableName(table)
            .key(keyOf(board(workspace, board), BINDING_GENERATION_SORT_KEY))
            .updateExpression("ADD #revision :one")
            .expressionAttributeNames(Map.of("#revision", "revision"))
            .expressionAttributeValues(
                Map.of(":one", AttributeValue.fromN("1"))))
        .build();
  }

  /** Confere a condição no item, sem gravá-lo. */
  static TransactWriteItem check(String table, Map<String, AttributeValue> key,
      Expression condition) {
    return TransactWriteItem.builder()
        .conditionCheck(check -> check.tableName(table).key(key)
            .conditionExpression(condition.expression())
            .expressionAttributeNames(condition.expressionNames())
            .expressionAttributeValues(condition.expressionValues()))
        .build();
  }
}
