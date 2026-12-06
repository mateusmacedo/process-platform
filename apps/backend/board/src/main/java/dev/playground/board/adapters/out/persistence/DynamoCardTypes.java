package dev.playground.board.adapters.out.persistence;

import dev.playground.board.config.BoardConfig;
import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.CardType;
import dev.playground.board.core.domain.model.CardTypeId;
import dev.playground.board.core.domain.model.Change;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.CardTypes;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
import software.amazon.awssdk.services.dynamodb.model.Update;

/**
 * NOTE: a criação grava o item inteiro; a gravação muda só o nome, a cor, os
 * campos e a revisão, com a condição da revisão lida, e não toca em
 * {@code usage}, que a troca de tipo de um cartão soma sem trocar a revisão. A
 * remoção tem a condição da revisão e de {@code usage} zero.
 */
@ApplicationScoped
public class DynamoCardTypes implements CardTypes {

  private static final int TYPE_ACTION = 0;
  private static final String CHANGED = "O tipo de cartão mudou desde a"
      + " última leitura. Recarregue e tente de novo.";
  private static final TableSchema<CardTypeItem> TYPE_SCHEMA = TableSchema
      .fromBean(CardTypeItem.class);

  private final String table;
  private final DynamoDbAsyncTable<CardTypeItem> types;
  private final CommandRecords records;

  DynamoCardTypes(DynamoDbEnhancedAsyncClient client, BoardConfig config,
      CommandRecords records) {
    this.table = config.tableName();
    this.types = client.table(config.tableName(), TYPE_SCHEMA);
    this.records = records;
  }

  @Override
  public Uni<List<CardType>> of(WorkspaceId workspace, BoardId board) {
    QueryEnhancedRequest request = QueryEnhancedRequest.builder()
        .queryConditional(QueryConditional.sortBeginsWith(Key.builder()
            .partitionValue(BoardTable.board(workspace, board))
            .sortValue(BoardTable.TYPE_PREFIX).build()))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> {
      List<CardType> found = new ArrayList<>();
      return types.query(request).items()
          .subscribe(item -> found.add(item.toCardType()))
          .thenApply(done -> found);
    });
  }

  @Override
  public Uni<CardType> find(WorkspaceId workspace, BoardId board,
      CardTypeId id) {
    GetItemEnhancedRequest request = GetItemEnhancedRequest.builder()
        .key(BoardTable.key(BoardTable.board(workspace, board),
            BoardTable.cardType(id)))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> types.getItem(request))
        .onItem().ifNotNull().transform(CardTypeItem::toCardType);
  }

  @Override
  public Uni<CardType> create(WorkspaceId workspace, Change<CardType> creation,
      CommandContext context) {
    CardType type = creation.state();
    Revision stored = type.revision().next();
    Map<String, AttributeValue> image = imageOf(workspace, type, stored);
    return commit(workspace, BoardTable.put(table, image, BoardTable.ABSENT),
        creation, context, Outcome.CREATED, image);
  }

  @Override
  public Uni<CardType> save(WorkspaceId workspace, Change<CardType> change,
      CommandContext context) {
    CardType type = change.state();
    Revision stored = type.revision().next();
    Map<String, AttributeValue> image = imageOf(workspace, type, stored);
    return commit(workspace, configuration(image, type.revision()), change,
        context, Outcome.CHANGED, image);
  }

  @Override
  public Uni<Void> delete(WorkspaceId workspace, Change<CardType> removal,
      CommandContext context) {
    CardType type = removal.state();
    TransactWriteItem deletion = BoardTable.delete(table,
        BoardTable.keyOf(BoardTable.board(workspace, type.board()),
            BoardTable.cardType(type.id())),
        unchangedAndUnused(type.revision()));
    return records
        .commit(List.of(deletion),
            new CommandRecords.Written(workspace, context, removal.facts(),
                type.revision().next(), Outcome.DELETED, null),
            DynamoCardTypes::refusal)
        .replaceWithVoid();
  }

  private Uni<CardType> commit(WorkspaceId workspace, TransactWriteItem write,
      Change<CardType> change, CommandContext context, Outcome outcome,
      Map<String, AttributeValue> image) {
    CardType type = change.state();
    Revision stored = type.revision().next();
    return records
        .commit(List.of(write),
            new CommandRecords.Written(workspace, context, change.facts(),
                stored, outcome, image),
            DynamoCardTypes::refusal)
        .map(winner -> winner == null
            ? revised(type, stored)
            : winner.result(CardType.class));
  }

  private static Map<String, AttributeValue> imageOf(WorkspaceId workspace,
      CardType type, Revision stored) {
    return TYPE_SCHEMA.itemToMap(CardTypeItem.of(workspace, type, stored),
        true);
  }

  /** Muda só os atributos que a gravação do tipo pode mudar. */
  private TransactWriteItem configuration(Map<String, AttributeValue> image,
      Revision read) {
    return TransactWriteItem.builder().update(Update.builder()
        .tableName(table)
        .key(BoardTable.keyOf(image.get("pk").s(), image.get("sk").s()))
        .updateExpression("SET #name = :name, #color = :color,"
            + " #fieldsSchema = :fieldsSchema, #revision = :next")
        .conditionExpression("#revision = :read")
        .expressionAttributeNames(Map.of("#name", "name", "#color", "color",
            "#fieldsSchema", "fieldsSchema", "#revision", "revision"))
        .expressionAttributeValues(Map.of(":name", image.get("name"),
            ":color", image.get("color"), ":fieldsSchema",
            image.get("fieldsSchema"), ":next", image.get("revision"),
            ":read", AttributeValue.fromN(Long.toString(read.value()))))
        .build()).build();
  }

  private static Expression unchangedAndUnused(Revision revision) {
    return Expression.builder()
        .expression("#revision = :revision AND #usage = :none")
        .putExpressionName("#revision", "revision")
        .putExpressionName("#usage", "usage")
        .putExpressionValue(":revision",
            AttributeValue.fromN(Long.toString(revision.value())))
        .putExpressionValue(":none", AttributeValue.fromN("0"))
        .build();
  }

  private static Throwable refusal(TransactionCanceledException canceled) {
    if (BoardTable.refusedAt(canceled, TYPE_ACTION)) {
      return BoardError.preconditionFailed(CHANGED);
    }
    return canceled;
  }

  private static CardType revised(CardType type, Revision stored) {
    return new CardType(type.id(), type.board(), type.name(), type.color(),
        type.fields(), type.usage(), type.createdAt(), stored);
  }
}
