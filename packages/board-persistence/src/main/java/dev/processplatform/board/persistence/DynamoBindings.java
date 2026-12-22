package dev.processplatform.board.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.outbox.TransactionActions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.GetItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: a ativação e a remoção gravam, numa transação com o recibo e a outbox
 * do {@link CommandRecords}, a versão de cabeça, com a condição da versão
 * lida (ou de não existir, na primeira), e a versão guardada, com a condição
 * de ainda não existir: duas gravações sobre a mesma leitura não gravam as
 * duas. A cabeça inativa fica fora da leitura dos vínculos em uso.
 */
@ApplicationScoped
public class DynamoBindings implements Bindings {

  private static final int IN_USE_ACTION = 0;
  private static final int KEPT_ACTION = 1;
  private static final String CHANGED = "O vínculo recebeu outra mudança"
      + " desde a leitura. Recarregue e tente de novo.";
  static final TableSchema<BindingItem> BINDING_SCHEMA = TableSchema
      .fromBean(BindingItem.class);

  private final String table;
  private final DynamoDbAsyncTable<BindingItem> bindings;
  private final CommandRecords records;

  public DynamoBindings(DynamoDbEnhancedAsyncClient client,
      TableName tableName, CommandRecords records) {
    this.table = tableName.value();
    this.bindings = client.table(tableName.value(), BINDING_SCHEMA);
    this.records = records;
  }

  @Override
  public Uni<List<BoardBindingVersion>> current(WorkspaceId workspace,
      BoardId board) {
    QueryEnhancedRequest request = QueryEnhancedRequest.builder()
        .queryConditional(QueryConditional.sortBeginsWith(Key.builder()
            .partitionValue(BoardTable.board(workspace, board))
            .sortValue(BoardTable.BINDING_PREFIX).build()))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> {
      List<BoardBindingVersion> found = new ArrayList<>();
      return bindings.query(request).items()
          .subscribe(item -> found.add(item.toBinding()))
          .thenApply(done -> inUse(found));
    });
  }

  @Override
  public Uni<BoardBindingVersion> head(WorkspaceId workspace, BoardId board,
      BindingKey key) {
    GetItemEnhancedRequest request = GetItemEnhancedRequest.builder()
        .key(BoardTable.key(BoardTable.board(workspace, board),
            BoardTable.binding(key)))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> bindings.getItem(request))
        .onItem().ifNotNull().transform(BindingItem::toBinding);
  }

  @Override
  public Uni<BoardBindingVersion> version(WorkspaceId workspace, BoardId board,
      BindingKey key, int version) {
    GetItemEnhancedRequest request = GetItemEnhancedRequest.builder()
        .key(BoardTable.key(BoardTable.board(workspace, board),
            BoardTable.bindingVersion(key, version)))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> bindings.getItem(request))
        .onItem().ifNotNull().transform(BindingItem::toBinding);
  }

  @Override
  public Uni<BoardBindingVersion> activate(WorkspaceId workspace,
      Change<BoardBindingVersion> activation, CommandContext context) {
    return written(workspace, activation, context);
  }

  @Override
  public Uni<BoardBindingVersion> remove(WorkspaceId workspace,
      Change<BoardBindingVersion> removal, CommandContext context) {
    return written(workspace, removal, context);
  }

  private Uni<BoardBindingVersion> written(WorkspaceId workspace,
      Change<BoardBindingVersion> activation, CommandContext context) {
    BoardBindingVersion binding = activation.state();
    Map<String, AttributeValue> inUse = BINDING_SCHEMA
        .itemToMap(BindingItem.inUse(workspace, binding), true);
    Map<String, AttributeValue> kept = BINDING_SCHEMA
        .itemToMap(BindingItem.kept(workspace, binding), true);
    Expression overRead = binding.version() == 1
        ? BoardTable.ABSENT
        : BoardTable.revisionIs(binding.version() - 1L);
    List<TransactWriteItem> writes = List.of(
        BoardTable.put(table, inUse, overRead),
        BoardTable.put(table, kept, BoardTable.ABSENT));
    return records
        .commit(writes,
            new CommandRecords.Written(workspace, context, activation.facts(),
                binding.revision(), Outcome.CHANGED, inUse),
            DynamoBindings::refusal)
        .map(winner -> winner == null
            ? binding
            : winner.result(BoardBindingVersion.class));
  }

  private static List<BoardBindingVersion> inUse(
      List<BoardBindingVersion> heads) {
    List<BoardBindingVersion> active = new ArrayList<>();
    for (BoardBindingVersion head : heads) {
      if (head.active()) {
        active.add(head);
      }
    }
    return active;
  }

  private static Throwable refusal(TransactionCanceledException canceled) {
    if (TransactionActions.refusedAt(canceled, IN_USE_ACTION)
        || TransactionActions.refusedAt(canceled, KEPT_ACTION)) {
      return BoardError.preconditionFailed(CHANGED);
    }
    return canceled;
  }
}
