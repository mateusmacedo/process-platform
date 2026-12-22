package dev.processplatform.outbox;

import static dev.processplatform.outbox.ItemAttributes.text;

import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.ChangeLog.Position;
import dev.processplatform.outbox.ChangeLog.Scope;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

/**
 * Lê o registro de mudanças do workspace ({@link ChangeLog}): os itens depois
 * de uma posição e antes de {@code until}, em ordem crescente, até
 * {@code limit}. O item vencido que o TTL ainda não apagou é pulado, e o
 * cursor anda sobre ele.
 *
 * <p>
 * WHY: a consulta pede um item além do limite, para saber se ainda há algum
 * elegível depois da página; o corte por {@code until} é feito aqui, porque a
 * condição de chave aceita só uma comparação na ordenação, e a primeira chave
 * nova demais encerra a página, já que as seguintes são mais novas. O índice
 * global é eventual: quem chama dá a margem em {@code until}.
 */
public class ChangeLogReader implements ChangeFeed.Source {

  private static final Logger LOG = Logger.getLogger(ChangeLogReader.class);
  private static final String TYPE = "type";
  private static final String AGGREGATE_ID = "aggregateId";
  private static final String AGGREGATE_VERSION = "aggregateVersion";
  private static final String OCCURRED_AT = "occurredAt";

  /** Um item do registro, com a posição dele. */
  public record Change(Position position, String resourceType,
      String aggregateId, long aggregateVersion, Scope scope, String type,
      Instant occurredAt) {

    public Change {
      Objects.requireNonNull(position, "position");
      Objects.requireNonNull(resourceType, "resourceType");
      Objects.requireNonNull(aggregateId, AGGREGATE_ID);
      Objects.requireNonNull(scope, "scope");
      Objects.requireNonNull(type, "type");
      Objects.requireNonNull(occurredAt, OCCURRED_AT);
    }
  }

  /**
   * NOTE: {@code last} é a posição do último item lido, entregue ou pulado,
   * e vazia quando nenhum foi; {@code hasMore} diz se ficou item elegível
   * depois da página.
   */
  public record Page(List<Change> changes, Optional<Position> last,
      boolean hasMore) {

    public Page {
      changes = List.copyOf(changes);
      Objects.requireNonNull(last, "last");
    }
  }

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final Clock clock;

  public ChangeLogReader(DynamoDbAsyncClient dynamo, String table,
      Clock clock) {
    this.dynamo = Objects.requireNonNull(dynamo, "dynamo");
    this.table = Objects.requireNonNull(table, "table");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Uni<Page> after(String workspaceId, Position after, Instant until,
      int limit) {
    QueryRequest request = QueryRequest.builder().tableName(table)
        .indexName(ChangeLog.INDEX)
        .keyConditionExpression("#partition = :partition AND #sort > :after")
        .expressionAttributeNames(Map.of("#partition", ChangeLog.PARTITION,
            "#sort", ChangeLog.SORT))
        .expressionAttributeValues(
            Map.of(":partition", text(ChangeLog.partition(workspaceId)),
                ":after", text(after.sortKey())))
        .scanIndexForward(true).limit(limit + 1).build();
    return Uni.createFrom().completionStage(() -> dynamo.query(request))
        .map(response -> pageOf(response, until, limit));
  }

  private Page pageOf(QueryResponse response, Instant until, int limit) {
    Instant now = clock.instant();
    List<Change> changes = new ArrayList<>();
    Position last = null;
    for (Map<String, AttributeValue> item : response.items()) {
      Optional<Position> position = textOf(item, ChangeLog.SORT)
          .flatMap(Position::of);
      if (position.isEmpty()) {
        LOG.warnf("Change log item skipped, unreadable sort key table=%s",
            table);
        continue;
      }
      if (!position.get().at().isBefore(until)) {
        return new Page(changes, Optional.ofNullable(last), false);
      }
      if (changes.size() == limit) {
        return new Page(changes, Optional.ofNullable(last), true);
      }
      last = position.get();
      if (!expired(item, now)) {
        changeOf(item, position.get()).ifPresent(changes::add);
      }
    }
    return new Page(changes, Optional.ofNullable(last),
        hasMore(response));
  }

  /**
   * WHY: o DynamoDB apaga o item vencido sem hora exata (ADR 0032); quem lê
   * confere a expiração.
   */
  private static boolean expired(Map<String, AttributeValue> item,
      Instant now) {
    AttributeValue expiresAt = item.get(OutboxItem.EXPIRES_AT);
    if (expiresAt == null || expiresAt.n() == null) {
      return false;
    }
    return Long.parseLong(expiresAt.n()) <= now.getEpochSecond();
  }

  private Optional<Change> changeOf(Map<String, AttributeValue> item,
      Position position) {
    Optional<String> resourceType = textOf(item, ChangeLog.RESOURCE_TYPE);
    Optional<String> aggregateId = textOf(item, AGGREGATE_ID);
    Optional<String> type = textOf(item, TYPE);
    Optional<Long> version = versionOf(item);
    Optional<Instant> occurredAt = instantOf(item);
    boolean complete = resourceType.isPresent() && aggregateId.isPresent()
        && type.isPresent() && version.isPresent() && occurredAt.isPresent();
    if (!complete) {
      LOG.warnf("Change log item skipped, missing attributes table=%s"
          + " eventId=%s", table, position.eventId());
      return Optional.empty();
    }
    return Optional.of(new Change(position, resourceType.get(),
        aggregateId.get(), version.get(), scopeOf(item), type.get(),
        occurredAt.get()));
  }

  private static Scope scopeOf(Map<String, AttributeValue> item) {
    return new Scope(textOf(item, ChangeLog.BOARD_ID),
        textOf(item, ChangeLog.CARD_ID), textOf(item, ChangeLog.RUN_ID),
        textOf(item, ChangeLog.TASK_ID));
  }

  private static Optional<Long> versionOf(Map<String, AttributeValue> item) {
    AttributeValue version = item.get(AGGREGATE_VERSION);
    if (version == null || version.n() == null) {
      return Optional.empty();
    }
    try {
      return Optional.of(Long.parseLong(version.n()));
    } catch (NumberFormatException notAWholeNumber) {
      return Optional.empty();
    }
  }

  private static Optional<Instant> instantOf(
      Map<String, AttributeValue> item) {
    Optional<String> stored = textOf(item, OCCURRED_AT);
    if (stored.isEmpty()) {
      return Optional.empty();
    }
    try {
      return Optional.of(Instant.parse(stored.get()));
    } catch (DateTimeParseException notAnInstant) {
      return Optional.empty();
    }
  }

  private static Optional<String> textOf(Map<String, AttributeValue> item,
      String attribute) {
    AttributeValue value = item.get(attribute);
    if (value == null) {
      return Optional.empty();
    }
    return Optional.ofNullable(value.s()).filter(text -> !text.isBlank());
  }

  private static boolean hasMore(QueryResponse response) {
    return response.hasLastEvaluatedKey()
        && !response.lastEvaluatedKey().isEmpty();
  }
}
