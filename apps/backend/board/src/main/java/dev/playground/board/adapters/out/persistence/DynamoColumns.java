package dev.playground.board.adapters.out.persistence;

import dev.playground.board.config.BoardConfig;
import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Columns;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.ArrayList;
import java.util.List;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.DeleteItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.PutItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;

/**
 * NOTE: a coluna é gravada inteira, com a condição da revisão lida. Isso não
 * perde a ocupação, porque o movimento de cartões também troca a revisão da
 * coluna: a ocupação nunca muda sem a revisão mudar junto.
 */
@ApplicationScoped
public class DynamoColumns implements Columns {

  private static final String CHANGED = "A coluna mudou desde a última"
      + " leitura. Recarregue e tente de novo.";

  private final DynamoDbAsyncTable<ColumnItem> columns;

  DynamoColumns(DynamoDbEnhancedAsyncClient client, BoardConfig config) {
    this.columns = client.table(config.tableName(),
        TableSchema.fromBean(ColumnItem.class));
  }

  @Override
  public Uni<List<Column>> of(WorkspaceId workspace, BoardId board) {
    QueryEnhancedRequest request = QueryEnhancedRequest.builder()
        .queryConditional(QueryConditional.sortBeginsWith(Key.builder()
            .partitionValue(BoardTable.board(workspace, board))
            .sortValue(BoardTable.COLUMN_PREFIX).build()))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> {
      List<Column> found = new ArrayList<>();
      return columns.query(request).items()
          .subscribe(item -> found.add(item.toColumn()))
          .thenApply(done -> found);
    });
  }

  @Override
  public Uni<Column> create(WorkspaceId workspace, Column column) {
    return put(workspace, column, BoardTable.ABSENT);
  }

  @Override
  public Uni<Column> save(WorkspaceId workspace, Column column) {
    return put(workspace, column,
        BoardTable.revisionIs(column.revision().value()));
  }

  @Override
  public Uni<Void> delete(WorkspaceId workspace, Column column) {
    DeleteItemEnhancedRequest request = DeleteItemEnhancedRequest.builder()
        .key(BoardTable.key(BoardTable.board(workspace, column.board()),
            BoardTable.column(column.id())))
        .conditionExpression(
            BoardTable.unchangedAndUnoccupied(column.revision().value()))
        .build();
    return refusingStale(
        Uni.createFrom().completionStage(() -> columns.deleteItem(request)))
        .replaceWithVoid();
  }

  private Uni<Column> put(WorkspaceId workspace, Column column,
      Expression condition) {
    Revision stored = column.revision().next();
    PutItemEnhancedRequest<ColumnItem> request = PutItemEnhancedRequest
        .builder(ColumnItem.class)
        .item(ColumnItem.of(workspace, column, stored))
        .conditionExpression(condition).build();
    return refusingStale(
        Uni.createFrom().completionStage(() -> columns.putItem(request)))
        .replaceWith(revised(column, stored));
  }

  private static <T> Uni<T> refusingStale(Uni<T> write) {
    return write.onFailure(ConditionalCheckFailedException.class)
        .transform(stale -> BoardError.preconditionFailed(CHANGED));
  }

  private static Column revised(Column column, Revision stored) {
    return new Column(column.id(), column.board(), column.name(),
        column.position(), column.wip(), column.hidden(), column.locked(),
        column.occupancy(), column.cardsEnd(), stored);
  }
}
