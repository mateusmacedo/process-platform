package dev.processplatform.access.adapters.out.persistence;

import java.util.List;

import dev.processplatform.access.config.AccessConfig;
import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Groups;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.outbox.TransactionActions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.document.EnhancedDocument;
import software.amazon.awssdk.enhanced.dynamodb.model.GetItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactDeleteItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactPutItemEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: o agrupamento e a reserva do nome dele andam juntos, em transação: criar
 * grava os dois, renomear troca a reserva e excluir apaga os dois. A primeira
 * ação é sempre a do agrupamento, com a versão lida, e a segunda, quando o nome
 * é novo, é a da reserva. Mudar só as pessoas não toca na reserva.
 */
@ApplicationScoped
public class DynamoGroups implements Groups {

  private static final int NAME_ACTION = 1;
  private static final String WHAT = "O agrupamento";
  private static final String NAME_TAKEN = "Outro agrupamento deste tipo já tem"
      + " esse nome";

  private final DynamoDbEnhancedAsyncClient client;
  private final DynamoDbAsyncTable<GroupItem> groups;
  private final DynamoDbAsyncTable<GroupNameItem> names;
  private final DynamoDbAsyncTable<EnhancedDocument> receipts;

  DynamoGroups(DynamoDbEnhancedAsyncClient client, AccessConfig config) {
    this.client = client;
    this.groups = client.table(config.tableName(),
        TableSchema.fromBean(GroupItem.class));
    this.names = client.table(config.tableName(),
        TableSchema.fromBean(GroupNameItem.class));
    this.receipts = client.table(config.tableName(), AccessTable.DOCUMENTS);
  }

  @Override
  public Uni<List<DirectoryGroup>> in(WorkspaceId workspace) {
    QueryConditional groupsOfTheWorkspace = QueryConditional.sortBeginsWith(
        AccessTable.key(AccessTable.workspace(workspace),
            AccessTable.GROUP_PREFIX));
    return AccessTable.collect(groups.query(groupsOfTheWorkspace).items(),
        GroupItem::toGroup);
  }

  @Override
  public Uni<DirectoryGroup> find(WorkspaceId workspace, GroupId id) {
    GetItemEnhancedRequest strong = GetItemEnhancedRequest.builder()
        .key(GroupItem.key(workspace, id)).consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> groups.getItem(strong))
        .onItem().ifNotNull().transform(GroupItem::toGroup);
  }

  @Override
  public Uni<DirectoryGroup> add(WorkspaceId workspace, DirectoryGroup group,
      NewReceipt receipt) {
    Uni<DirectoryGroup> write = Uni.createFrom()
        .completionStage(() -> client.transactWriteItems(request -> request
            .addPutItem(groups, GroupItem.of(workspace, group))
            .addPutItem(names, reservation(workspace, group))
            .addPutItem(receipts, ReceiptWrites.put(receipt))))
        .replaceWith(saved(group));
    return AccessTable.disputedCreationAsConflict(
        refusingTakenName(ReceiptWrites.settling(write, 2)));
  }

  @Override
  public Uni<DirectoryGroup> replace(WorkspaceId workspace, DirectoryGroup read,
      DirectoryGroup changed, NewReceipt receipt) {
    if (read.normalizedName().equals(changed.normalizedName())) {
      return overwrite(workspace, changed, receipt);
    }
    Uni<DirectoryGroup> write = Uni.createFrom()
        .completionStage(() -> client.transactWriteItems(request -> request
            .addPutItem(groups, GroupItem.of(workspace, changed))
            .addPutItem(names, reservation(workspace, changed))
            .addDeleteItem(names, GroupNameItem.key(workspace, read))
            .addPutItem(receipts, ReceiptWrites.put(receipt))))
        .replaceWith(saved(changed));
    return refusingTakenName(ReceiptWrites.settlingReceipt(write, 3));
  }

  @Override
  public Uni<Void> delete(WorkspaceId workspace, DirectoryGroup group,
      NewReceipt receipt) {
    TransactDeleteItemEnhancedRequest ifUnchanged = TransactDeleteItemEnhancedRequest
        .builder().key(GroupItem.key(workspace, group.id()))
        .conditionExpression(AccessTable.versionIs(group.version())).build();
    Uni<Void> remove = Uni.createFrom()
        .completionStage(() -> client.transactWriteItems(request -> request
            .addDeleteItem(groups, ifUnchanged)
            .addDeleteItem(names, GroupNameItem.key(workspace, group))
            .addPutItem(receipts, ReceiptWrites.put(receipt))));
    return AccessTable
        .refusingStaleTransaction(ReceiptWrites.settlingReceipt(remove, 2),
            WHAT);
  }

  private Uni<DirectoryGroup> overwrite(WorkspaceId workspace,
      DirectoryGroup changed, NewReceipt receipt) {
    Uni<DirectoryGroup> write = Uni.createFrom()
        .completionStage(() -> client.transactWriteItems(request -> request
            .addPutItem(groups, GroupItem.of(workspace, changed))
            .addPutItem(receipts, ReceiptWrites.put(receipt))))
        .replaceWith(saved(changed));
    return AccessTable
        .refusingStaleTransaction(ReceiptWrites.settlingReceipt(write, 1),
            WHAT);
  }

  private static DirectoryGroup saved(DirectoryGroup group) {
    return group.savedAs(group.version() + 1);
  }

  private static TransactPutItemEnhancedRequest<GroupNameItem> reservation(
      WorkspaceId workspace, DirectoryGroup group) {
    return TransactPutItemEnhancedRequest.builder(GroupNameItem.class)
        .item(GroupNameItem.of(workspace, group))
        .conditionExpression(AccessTable.ABSENT).build();
  }

  private static Uni<DirectoryGroup> refusingTakenName(
      Uni<DirectoryGroup> write) {
    return AccessTable.refusingStaleTransaction(write, WHAT)
        .onFailure(DynamoGroups::nameRefused)
        .transform(refused -> AccessError.groupNameTaken(NAME_TAKEN));
  }

  private static boolean nameRefused(Throwable failure) {
    return failure instanceof TransactionCanceledException canceled
        && TransactionActions.refusedAt(canceled, NAME_ACTION);
  }
}
