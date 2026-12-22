package dev.processplatform.board.persistence;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.board.core.domain.model.CardActivity;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.CardActivities;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.Page;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;

/**
 * NOTE: lê a faixa do histórico na partição do cartão, que o
 * {@link CommandRecords} grava na transação de cada comando, de trás para
 * frente: a chave começa pelo instante e termina no {@code eventId}, e por
 * isso a ordem inversa da chave é a do mais recente ao mais antigo, com o
 * mesmo instante desempatado pelo {@code eventId}.
 */
@ApplicationScoped
public class DynamoCardActivities implements CardActivities {

  private static final TableSchema<ActivityItem> ACTIVITY_SCHEMA = TableSchema
      .fromBean(ActivityItem.class);

  private final DynamoDbAsyncTable<ActivityItem> activities;

  public DynamoCardActivities(DynamoDbEnhancedAsyncClient client,
      TableName tableName) {
    this.activities = client.table(tableName.value(), ACTIVITY_SCHEMA);
  }

  @Override
  public Uni<Results> list(WorkspaceId workspace, Listing listing) {
    return Uni.createFrom().completionStage(() -> {
      QueryEnhancedRequest.Builder request = QueryEnhancedRequest.builder()
          .queryConditional(activityOf(workspace, listing.card()))
          .scanIndexForward(false).limit(listing.limit()).consistentRead(true);
      ActivityCursor.decode(workspace, listing.card(), listing.cursor())
          .ifPresent(request::exclusiveStartKey);
      List<Page<ActivityItem>> pages = new ArrayList<>(1);
      return activities.query(request.build()).limit(1).subscribe(pages::add)
          .thenApply(done -> pages.get(0));
    }).map(DynamoCardActivities::results);
  }

  private static Results results(Page<ActivityItem> page) {
    List<CardActivity> entries = new ArrayList<>();
    for (ActivityItem item : page.items()) {
      entries.add(item.toActivity());
    }
    return new Results(entries, ActivityCursor.encode(page.lastEvaluatedKey()));
  }

  private static QueryConditional activityOf(WorkspaceId workspace,
      CardId card) {
    return QueryConditional.sortBeginsWith(BoardTable
        .key(BoardTable.card(workspace, card), BoardTable.ACTIVITY_PREFIX));
  }
}
