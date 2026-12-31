package dev.processplatform.board.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.outbox.TransactionActions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: a coluna é gravada inteira, com a condição da revisão lida, numa
 * transação com o recibo e a outbox do {@link CommandRecords}. Isso não perde a
 * ocupação, porque o movimento de cartões também troca a revisão da coluna: a
 * ocupação nunca muda sem a revisão mudar junto.
 */
@ApplicationScoped
public class DynamoColumns implements Columns {

  private static final int COLUMN_ACTION = 0;
  private static final int BINDINGS_ACTION = 1;
  private static final String CHANGED = "A coluna mudou desde a última"
      + " leitura. Recarregue e tente de novo.";
  private static final TableSchema<ColumnItem> COLUMN_SCHEMA = TableSchema
      .fromBean(ColumnItem.class);

  private final String table;
  private final DynamoDbAsyncTable<ColumnItem> columns;
  private final CommandRecords records;

  public DynamoColumns(DynamoDbEnhancedAsyncClient client, TableName tableName,
      CommandRecords records) {
    this.table = tableName.value();
    this.columns = client.table(tableName.value(), COLUMN_SCHEMA);
    this.records = records;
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
  public Uni<Column> create(WorkspaceId workspace, Change<Column> creation,
      CommandContext context) {
    return put(workspace, creation, context, BoardTable.ABSENT,
        Outcome.CREATED);
  }

  @Override
  public Uni<Column> save(WorkspaceId workspace, Change<Column> change,
      CommandContext context) {
    return put(workspace, change, context,
        BoardTable.revisionIs(change.state().revision().value()),
        Outcome.CHANGED);
  }

  @Override
  public Uni<Void> delete(WorkspaceId workspace, Change<Column> removal,
      Revision bindings,
      CommandContext context) {
    Column column = removal.state();
    TransactWriteItem deletion = BoardTable.delete(table,
        BoardTable.keyOf(BoardTable.board(workspace, column.board()),
            BoardTable.column(column.id())),
        BoardTable.unchangedAndUnoccupied(column.revision().value()));
    return records
        .commit(
            List.of(deletion, BoardTable.bindingsUnchanged(table, workspace,
                column.board(), bindings)),
            new CommandRecords.Written(workspace, context, removal.facts(),
                column.revision().next(), Outcome.DELETED, null)
                .on(column.board()),
            DynamoColumns::refusal)
        .replaceWithVoid();
  }

  private Uni<Column> put(WorkspaceId workspace, Change<Column> change,
      CommandContext context, Expression condition, Outcome outcome) {
    Column column = change.state();
    Revision stored = column.revision().next();
    Map<String, AttributeValue> image = COLUMN_SCHEMA
        .itemToMap(ColumnItem.of(workspace, column, stored), true);
    return records
        .commit(List.of(BoardTable.put(table, image, condition)),
            new CommandRecords.Written(workspace, context, change.facts(),
                stored, outcome, image).on(column.board()),
            DynamoColumns::refusal)
        .map(winner -> winner == null
            ? revised(column, stored)
            : winner.result(Column.class));
  }

  private static Throwable refusal(TransactionCanceledException canceled) {
    if (TransactionActions.refusedAt(canceled, COLUMN_ACTION)
        || TransactionActions.refusedAt(canceled, BINDINGS_ACTION)) {
      return BoardError.preconditionFailed(CHANGED);
    }
    return canceled;
  }

  private static Column revised(Column column, Revision stored) {
    return new Column(column.id(), column.board(), column.name(),
        column.position(), column.wip(), column.hidden(), column.locked(),
        column.occupancy(), column.cardsEnd(), stored);
  }
}
