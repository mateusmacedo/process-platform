package dev.processplatform.board.persistence;

import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.ColumnId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.EventStartClaim;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.outbox.TransactionActions;
import io.smallrye.mutiny.Multi;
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
 * duas. A cabeça inativa fica fora da leitura dos vínculos em uso. As
 * reservas do vínculo por evento ({@link EventStartItem}) vão na mesma
 * transação, depois das versões.
 */
@ApplicationScoped
public class DynamoBindings implements Bindings {

  private static final String CHANGED = "O vínculo recebeu outra mudança"
      + " desde a leitura. Recarregue e tente de novo.";
  static final TableSchema<BindingItem> BINDING_SCHEMA = TableSchema
      .fromBean(BindingItem.class);
  static final TableSchema<EventStartItem> EVENT_START_SCHEMA = TableSchema
      .fromBean(EventStartItem.class);

  private static final Expression PRESENT = Expression.builder()
      .expression("attribute_exists(pk)").build();

  private final String table;
  private final DynamoDbAsyncTable<BindingGenerationItem> generations;
  private final DynamoDbAsyncTable<BindingItem> bindings;
  private final DynamoDbAsyncTable<EventStartItem> eventStarts;
  private final CommandRecords records;

  public DynamoBindings(DynamoDbEnhancedAsyncClient client,
      TableName tableName, CommandRecords records) {
    this.table = tableName.value();
    this.bindings = client.table(tableName.value(), BINDING_SCHEMA);
    this.eventStarts = client.table(tableName.value(), EVENT_START_SCHEMA);
    this.generations = client.table(tableName.value(),
        TableSchema.fromBean(BindingGenerationItem.class));
    this.records = records;
  }

  @Override
  public Uni<Revision> generation(WorkspaceId workspace, BoardId board) {
    GetItemEnhancedRequest request = GetItemEnhancedRequest.builder()
        .key(BoardTable.key(BoardTable.board(workspace, board),
            BoardTable.BINDING_GENERATION_SORT_KEY))
        .consistentRead(true).build();
    return Uni.createFrom()
        .completionStage(() -> generations.getItem(request))
        .map(item -> item == null
            ? Revision.unsaved()
            : new Revision(item.getRevision()));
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
  public Uni<List<EventStartClaim>> owners(WorkspaceId workspace,
      List<EventStartClaim> wanted) {
    return Multi.createFrom().iterable(wanted).onItem()
        .transformToUniAndConcatenate(claim -> ownerOf(workspace, claim))
        .collect().asList();
  }

  /** O dono da reserva, ou {@code null} quando ela está livre. */
  private Uni<EventStartClaim> ownerOf(WorkspaceId workspace,
      EventStartClaim claim) {
    GetItemEnhancedRequest request = GetItemEnhancedRequest.builder()
        .key(BoardTable.key(BoardTable.eventStart(workspace, claim),
            BoardTable.OWNER_SORT_KEY))
        .consistentRead(true).build();
    return Uni.createFrom()
        .completionStage(() -> eventStarts.getItem(request)).onItem()
        .ifNotNull().transform(item -> item.ownerOf(claim));
  }

  @Override
  public Uni<BoardBindingVersion> activate(WorkspaceId workspace,
      Change<BoardBindingVersion> activation, EventStartClaim.Changes claims,
      CommandContext context) {
    return written(workspace, activation, claims,
        citing(workspace, activation.state()), context);
  }

  @Override
  public Uni<BoardBindingVersion> remove(WorkspaceId workspace,
      Change<BoardBindingVersion> removal, EventStartClaim.Changes claims,
      CommandContext context) {
    return written(workspace, removal, claims, List.of(), context);
  }

  private Uni<BoardBindingVersion> written(WorkspaceId workspace,
      Change<BoardBindingVersion> activation, EventStartClaim.Changes claims,
      List<TransactWriteItem> citations, CommandContext context) {
    BoardBindingVersion binding = activation.state();
    Map<String, AttributeValue> inUse = BINDING_SCHEMA
        .itemToMap(BindingItem.inUse(workspace, binding), true);
    Map<String, AttributeValue> kept = BINDING_SCHEMA
        .itemToMap(BindingItem.kept(workspace, binding), true);
    Expression overRead = binding.version() == 1
        ? BoardTable.ABSENT
        : BoardTable.revisionIs(binding.version() - 1L);
    List<TransactWriteItem> writes = new ArrayList<>();
    writes.add(BoardTable.put(table, inUse, overRead));
    writes.add(BoardTable.put(table, kept, BoardTable.ABSENT));
    writes.addAll(claimWrites(workspace, claims));
    writes.addAll(citations);
    int conditions = writes.size();
    return records
        .commit(writes,
            new CommandRecords.Written(workspace, context, activation.facts(),
                binding.revision(), Outcome.CHANGED, inUse),
            canceled -> refusal(canceled, conditions))
        .map(winner -> winner == null
            ? binding
            : winner.result(BoardBindingVersion.class));
  }

  /**
   * WHY: a ativação só vale com as colunas que cita ainda no quadro, e conta na
   * geração que a remoção de coluna confere.
   */
  private List<TransactWriteItem> citing(WorkspaceId workspace,
      BoardBindingVersion binding) {
    List<TransactWriteItem> writes = new ArrayList<>();
    for (ColumnId column : binding.terms().referencedColumns()) {
      writes.add(BoardTable.check(table,
          BoardTable.keyOf(BoardTable.board(workspace, binding.board()),
              BoardTable.column(column)),
          PRESENT));
    }
    writes.add(
        BoardTable.bindingsAdvanced(table, workspace, binding.board()));
    return writes;
  }

  private List<TransactWriteItem> claimWrites(WorkspaceId workspace,
      EventStartClaim.Changes claims) {
    List<TransactWriteItem> writes = new ArrayList<>();
    for (EventStartClaim claim : claims.held()) {
      writes.add(BoardTable.put(table,
          EVENT_START_SCHEMA.itemToMap(EventStartItem.of(workspace, claim),
              true),
          EventStartItem.freeOrOwnedBy(claim)));
    }
    for (EventStartClaim claim : claims.released()) {
      writes.add(BoardTable.delete(table,
          BoardTable.keyOf(BoardTable.eventStart(workspace, claim),
              BoardTable.OWNER_SORT_KEY),
          EventStartItem.freeOrOwnedBy(claim)));
    }
    return writes;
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

  /**
   * WHY: as {@code conditions} primeiras ações, as das versões e as das
   * reservas, dizem a mesma coisa quando recusam: outro vínculo gravou
   * depois da leitura, e quem chama lê de novo.
   */
  private static Throwable refusal(TransactionCanceledException canceled,
      int conditions) {
    for (int action = 0; action < conditions; action++) {
      if (TransactionActions.refusedAt(canceled, action)) {
        return BoardError.preconditionFailed(CHANGED);
      }
    }
    return canceled;
  }
}
