package dev.processplatform.access.adapters.out.persistence;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.access.config.AccessConfig;
import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Roles;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.outbox.TransactionActions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.document.EnhancedDocument;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactDeleteItemEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ReturnValuesOnConditionCheckFailure;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

@ApplicationScoped
public class DynamoRoles implements Roles {

  private static final String WHAT = "O papel";
  private static final String ASSIGNED = "O papel está atribuído a membros; "
      + "tire-o deles antes de excluir";

  private final DynamoDbEnhancedAsyncClient client;
  private final DynamoDbAsyncTable<RoleItem> roles;
  private final DynamoDbAsyncTable<EnhancedDocument> receipts;

  DynamoRoles(DynamoDbEnhancedAsyncClient client, AccessConfig config) {
    this.client = client;
    this.roles = client.table(config.tableName(),
        TableSchema.fromBean(RoleItem.class));
    this.receipts = client.table(config.tableName(), AccessTable.DOCUMENTS);
  }

  @Override
  public Uni<List<Role>> in(WorkspaceId workspace) {
    QueryConditional rolesOfTheWorkspace = QueryConditional.sortBeginsWith(
        AccessTable.key(AccessTable.workspace(workspace),
            AccessTable.ROLE_PREFIX));
    return AccessTable.collect(roles.query(rolesOfTheWorkspace).items(),
        RoleItem::toRole);
  }

  @Override
  public Uni<Role> save(WorkspaceId workspace, Role role, NewReceipt receipt) {
    Uni<Role> write = Uni.createFrom()
        .completionStage(() -> client.transactWriteItems(request -> request
            .addPutItem(roles, RoleItem.of(workspace, role))
            .addPutItem(receipts, ReceiptWrites.put(receipt))))
        .replaceWith(role.savedAs(role.version() + 1));
    Uni<Role> saved = AccessTable
        .refusingStaleTransaction(ReceiptWrites.settlingReceipt(write, 1),
            WHAT);
    return role.version() == 0
        ? AccessTable.disputedCreationAsConflict(saved)
        : saved;
  }

  @Override
  public Uni<Void> delete(WorkspaceId workspace, Role role,
      NewReceipt receipt) {
    TransactDeleteItemEnhancedRequest ifUnchanged = TransactDeleteItemEnhancedRequest
        .builder()
        .key(AccessTable.key(AccessTable.workspace(workspace),
            AccessTable.ROLE_PREFIX + role.id().value()))
        .conditionExpression(unchangedAndNotAssigned(role))
        .returnValuesOnConditionCheckFailure(
            ReturnValuesOnConditionCheckFailure.ALL_OLD)
        .build();
    Uni<Void> remove = Uni.createFrom()
        .completionStage(() -> client.transactWriteItems(request -> request
            .addDeleteItem(roles, ifUnchanged)
            .addPutItem(receipts, ReceiptWrites.put(receipt))));
    Uni<Void> settled = ReceiptWrites.settlingReceipt(remove, 1)
        .onFailure(failure -> assignedSinceRead(failure, role))
        .transform(failure -> AccessError.roleInUse(ASSIGNED));
    return AccessTable.refusingStaleTransaction(settled, WHAT);
  }

  private static Expression unchangedAndNotAssigned(Role role) {
    Expression version = AccessTable.versionIs(role.version());
    Expression.Builder unchanged = Expression.builder()
        .expressionNames(version.expressionNames());
    Map<String, AttributeValue> values = new HashMap<>(
        version.expressionValues());
    String mark = " AND attribute_not_exists(assignmentMark)";
    if (role.assignmentMark() != null) {
      mark = " AND assignmentMark = :mark";
      values.put(":mark", AttributeValue.fromS(role.assignmentMark()));
    }
    return unchanged.expression(version.expression() + mark)
        .expressionValues(values).build();
  }

  // WHY: com a versão igual à lida, só a marca de atribuição pode ter recusado
  // a exclusão, e quem pediu precisa saber que o papel está em uso, e não que
  // ele mudou.
  private static boolean assignedSinceRead(Throwable failure, Role role) {
    if (!(failure instanceof TransactionCanceledException canceled)
        || !TransactionActions.refusedAt(canceled, 0)) {
      return false;
    }
    AttributeValue stored = canceled.cancellationReasons().get(0).item()
        .get("version");
    return stored != null
        && stored.n().equals(Long.toString(role.version()));
  }
}
