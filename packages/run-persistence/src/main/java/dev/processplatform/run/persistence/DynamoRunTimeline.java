package dev.processplatform.run.persistence;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.TimelineEntry;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.RunTimeline;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

/**
 * NOTE: a linha do tempo da execução, lida da partição dela com leitura
 * forte, do registro mais recente ao mais antigo. O cursor é a chave de
 * ordenação do último registro lido, em texto opaco, e só vale para a mesma
 * execução: o que não for um registro da linha do tempo é recusado.
 */
@ApplicationScoped
public class DynamoRunTimeline implements RunTimeline {

  private static final String INVALID_CURSOR = "O cursor da página é"
      + " inválido.";

  private final DynamoDbAsyncClient dynamo;
  private final String table;

  public DynamoRunTimeline(DynamoDbAsyncClient dynamo, TableName tableName) {
    this.dynamo = dynamo;
    this.table = tableName.value();
  }

  @Override
  public Uni<Results> list(WorkspaceId workspace, Listing listing) {
    String partition = RunTable.run(workspace, listing.run());
    QueryRequest.Builder request = QueryRequest.builder().tableName(table)
        .keyConditionExpression(
            RunTable.PARTITION_KEY + " = :partition AND begins_with("
                + RunTable.SORT_KEY + ", :prefix)")
        .expressionAttributeValues(Map.of(":partition",
            RunTable.text(partition), ":prefix",
            RunTable.text(RunTable.TIMELINE_PREFIX)))
        .scanIndexForward(false).consistentRead(true)
        .limit(listing.limit());
    if (listing.cursor() != null) {
      request.exclusiveStartKey(RunTable.keyOf(partition,
          sortKeyOf(listing.cursor())));
    }
    QueryRequest query = request.build();
    return Uni.createFrom().completionStage(() -> dynamo.query(query))
        .map(response -> {
          List<TimelineEntry> entries = new ArrayList<>();
          for (Map<String, AttributeValue> item : response.items()) {
            entries.add(TimelineItem.toEntry(item));
          }
          return new Results(entries, cursorAfter(response.lastEvaluatedKey()));
        });
  }

  private static String cursorAfter(Map<String, AttributeValue> lastKey) {
    if (lastKey == null || lastKey.isEmpty()) {
      return null;
    }
    return Base64.getUrlEncoder().withoutPadding().encodeToString(lastKey
        .get(RunTable.SORT_KEY).s().getBytes(StandardCharsets.UTF_8));
  }

  private static String sortKeyOf(String cursor) {
    String sort;
    try {
      sort = new String(Base64.getUrlDecoder().decode(cursor),
          StandardCharsets.UTF_8);
    } catch (IllegalArgumentException malformed) {
      throw RunError.invalidInput(INVALID_CURSOR);
    }
    if (!sort.startsWith(RunTable.TIMELINE_PREFIX)
        || sort.length() == RunTable.TIMELINE_PREFIX.length()) {
      throw RunError.invalidInput(INVALID_CURSOR);
    }
    return sort;
  }
}
