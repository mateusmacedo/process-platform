package dev.processplatform.assistance.persistence;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

import dev.processplatform.assistance.core.domain.model.MonthlySpend;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.idempotency.ReceiptScope;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * As chaves da tabela do {@code assistance} (ADR 0065). A partição é o
 * workspace (ADR 0033), e nela ficam a configuração, o gasto de cada mês e as
 * sugestões.
 */
final class AssistanceTable {

  static final String PARTITION = "pk";
  static final String SORT = "sk";
  static final String TYPE = "type";
  static final String TTL = "expiresAt";
  static final String SETTINGS_SORT = "SETTINGS";
  static final String SUGGESTION_PREFIX = "SUGGESTION#";
  static final String SPEND_PREFIX = "SPEND#";
  static final String OPEN_PREFIX = "OPEN#";
  static final String CLOSED_SORT = "CLOSED";
  static final String RECEIPT_PREFIX = "RECEIPT#";
  static final String PART_MARK = "#PART#";
  static final String CALL_MARK = "#CALL#";

  /** O índice esparso das mudanças, que só o item da sugestão preenche. */
  static final String CHANGES_INDEX = "gsi1";
  static final String CHANGES_PARTITION = "gsi1pk";
  static final String CHANGES_SORT = "gsi1sk";

  /** Quanto a sugestão vencida ainda fica gravada, para ser investigada. */
  static final Duration SUGGESTION_RETENTION = Duration.ofDays(1);
  /** Mais de um ano, para comparar o gasto de um mês com o do ano anterior. */
  static final Duration SPEND_RETENTION = Duration.ofDays(400);

  private static final DateTimeFormatter INSTANT = DateTimeFormatter
      .ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);

  private AssistanceTable() {
  }

  static Map<String, AttributeValue> settingsKey(WorkspaceId workspace) {
    return key(workspace, SETTINGS_SORT);
  }

  static Map<String, AttributeValue> suggestionKey(WorkspaceId workspace,
      SuggestionId id) {
    return key(workspace, SUGGESTION_PREFIX + id.value());
  }

  static Map<String, AttributeValue> openKey(WorkspaceId workspace,
      PersonId person) {
    return key(workspace, OPEN_PREFIX + person.value());
  }

  static Map<String, AttributeValue> closedKey(WorkspaceId workspace) {
    return Map.of(PARTITION,
        text(partitionOf(workspace) + "#" + CLOSED_SORT), SORT,
        text(CLOSED_SORT));
  }

  static String partPrefix(SuggestionId id) {
    return SUGGESTION_PREFIX + id.value() + PART_MARK;
  }

  /** WHY: os zeros à esquerda mantêm a ordem das partes na chave. */
  static String partSort(SuggestionId id, int seq) {
    return partPrefix(id) + String.format(Locale.ROOT, "%09d", seq);
  }

  static Map<String, AttributeValue> callKey(WorkspaceId workspace,
      SuggestionId id, int attempt, int call) {
    return key(workspace,
        SUGGESTION_PREFIX + id.value() + CALL_MARK + attempt + "#" + call);
  }

  static String partitionOf(WorkspaceId workspace) {
    return "WS#" + workspace.value();
  }

  static String changeSort(Instant at, String id) {
    return INSTANT.format(at) + "#" + id;
  }

  /** O mês é o do instante em UTC, igual para qualquer espaço. */
  static Map<String, AttributeValue> spendKey(WorkspaceId workspace,
      Instant at) {
    return key(workspace,
        SPEND_PREFIX + MonthlySpend.monthOf(at));
  }

  static AttributeValue text(String value) {
    return AttributeValue.builder().s(value).build();
  }

  static AttributeValue number(long value) {
    return AttributeValue.builder().n(Long.toString(value)).build();
  }

  static AttributeValue flag(boolean value) {
    return AttributeValue.builder().bool(value).build();
  }

  static AttributeValue instant(Instant value) {
    return text(INSTANT.format(value));
  }

  static Instant toInstant(AttributeValue value) {
    return value == null ? null : Instant.parse(value.s());
  }

  static Map<String, AttributeValue> receiptKey(WorkspaceId workspace,
      ReceiptScope scope) {
    return key(workspace,
        RECEIPT_PREFIX + scope.owner() + "#" + scope.key().value());
  }

  private static Map<String, AttributeValue> key(WorkspaceId workspace,
      String sort) {
    return Map.of(PARTITION, text(partitionOf(workspace)), SORT, text(sort));
  }
}
