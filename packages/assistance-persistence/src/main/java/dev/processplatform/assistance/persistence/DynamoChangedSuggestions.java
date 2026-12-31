package dev.processplatform.assistance.persistence;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.SuggestionChange;
import dev.processplatform.assistance.core.domain.model.SuggestionChanges;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.ChangedSuggestions;
import dev.processplatform.outbox.ChangeFeed;
import dev.processplatform.outbox.ChangeLog;
import dev.processplatform.outbox.ChangeLogReader;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

/**
 * As mudanças pelo índice esparso das sugestões, com o cursor, a margem e o
 * prazo dos outros donos ({@link ChangeFeed}).
 *
 * <p>
 * NOTE: o índice guarda só a última mudança de cada sugestão, e a leitura dele
 * é eventual.
 *
 * <p>
 * WHY: a mudança ainda dentro da margem também é entregue, sem mover o cursor.
 * Cada parte gravada leva a sugestão para o fim do índice, e a que muda mais
 * rápido do que a margem nunca sairia dela. Quem lê a recebe de novo quando a
 * margem passa, com a mesma revisão.
 */
@ApplicationScoped
public class DynamoChangedSuggestions implements ChangedSuggestions {

  private static final String RESOURCE = "suggestion";
  private static final ChangeFeed.Refusals REFUSALS = new ChangeFeed.Refusals(
      AssistanceError::invalidInput, AssistanceError::changesCursorExpired);

  private final DynamoDbAsyncClient dynamo;
  private final TableName table;
  private final Clock clock;

  public DynamoChangedSuggestions(DynamoDbAsyncClient dynamo, TableName table,
      Clock clock) {
    this.dynamo = dynamo;
    this.table = table;
    this.clock = clock;
  }

  @Override
  public Uni<SuggestionChanges> after(WorkspaceId workspace,
      Optional<String> cursor) {
    Map<String, SuggestionChange> read = new HashMap<>();
    ChangeFeed feed = new ChangeFeed(
        (id, after, until, limit) -> query(workspace, after, until, limit,
            read),
        clock, REFUSALS);
    return feed.read(workspace.value(), cursor)
        .map(page -> new SuggestionChanges(
            page.changes().stream()
                .map(change -> read.get(change.aggregateId())).toList(),
            page.cursor(), page.hasMore()));
  }

  private Uni<ChangeLogReader.Page> query(WorkspaceId workspace,
      ChangeLog.Position after, Instant until, int limit,
      Map<String, SuggestionChange> read) {
    String from = AssistanceTable.changeSort(after.at(), after.eventId());
    QueryRequest request = QueryRequest.builder().tableName(table.value())
        .indexName(AssistanceTable.CHANGES_INDEX)
        .keyConditionExpression("#pk = :pk AND #sk > :from")
        .expressionAttributeNames(
            Map.of("#pk", AssistanceTable.CHANGES_PARTITION, "#sk",
                AssistanceTable.CHANGES_SORT))
        .expressionAttributeValues(Map.of(":pk",
            AssistanceTable.text(AssistanceTable.partitionOf(workspace)),
            ":from", AssistanceTable.text(from)))
        .limit(limit).build();
    return Uni.createFrom().completionStage(() -> dynamo.query(request))
        .map(response -> pageOf(response, until, read));
  }

  /**
   * WHY: {@code hasMore} pede a página seguinte na hora; com o fim da página
   * ainda dentro da margem, ela viria igual.
   */
  private static ChangeLogReader.Page pageOf(QueryResponse response,
      Instant until, Map<String, SuggestionChange> read) {
    List<ChangeLogReader.Change> changes = new ArrayList<>();
    Optional<ChangeLog.Position> last = Optional.empty();
    boolean allSettled = true;
    for (Map<String, AttributeValue> item : response.items()) {
      String sort = item.get(AssistanceTable.CHANGES_SORT).s();
      int separator = sort.indexOf('#');
      ChangeLog.Position position = new ChangeLog.Position(
          Instant.parse(sort.substring(0, separator)),
          sort.substring(separator + 1));
      SuggestionChange change = changeOf(position.eventId(), item);
      read.put(position.eventId(), change);
      changes.add(new ChangeLogReader.Change(position, RESOURCE,
          position.eventId(), change.revision(),
          new ChangeLog.Scope(Optional.empty(), Optional.empty(),
              Optional.empty(), Optional.empty()),
          RESOURCE, position.at()));
      if (position.at().isBefore(until)) {
        last = Optional.of(position);
      } else {
        allSettled = false;
      }
    }
    boolean hasMore = allSettled && response.hasLastEvaluatedKey()
        && !response.lastEvaluatedKey().isEmpty();
    return new ChangeLogReader.Page(changes, last, hasMore);
  }

  private static SuggestionChange changeOf(String id,
      Map<String, AttributeValue> item) {
    return new SuggestionChange(new SuggestionId(id),
        new PersonId(item.get(SuggestionItems.PERSON_ID).s()),
        SuggestionIntent.of(item.get(SuggestionItems.INTENT).s())
            .orElseThrow(),
        Long.parseLong(item.get(SuggestionItems.REVISION).n()));
  }
}
