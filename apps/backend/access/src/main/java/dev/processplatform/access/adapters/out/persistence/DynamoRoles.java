package dev.processplatform.access.adapters.out.persistence;

import java.util.List;

import dev.processplatform.access.config.AccessConfig;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Roles;
import dev.processplatform.idempotency.NewReceipt;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.document.EnhancedDocument;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactDeleteItemEnhancedRequest;

@ApplicationScoped
public class DynamoRoles implements Roles {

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
    return AccessTable
        .refusingStaleTransaction(ReceiptWrites.settling(write, 1), "O papel");
  }

  @Override
  public Uni<Void> delete(WorkspaceId workspace, Role role,
      NewReceipt receipt) {
    TransactDeleteItemEnhancedRequest ifUnchanged = TransactDeleteItemEnhancedRequest
        .builder()
        .key(AccessTable.key(AccessTable.workspace(workspace),
            AccessTable.ROLE_PREFIX + role.id().value()))
        .conditionExpression(AccessTable.versionIs(role.version())).build();
    Uni<Void> remove = Uni.createFrom()
        .completionStage(() -> client.transactWriteItems(request -> request
            .addDeleteItem(roles, ifUnchanged)
            .addPutItem(receipts, ReceiptWrites.put(receipt))));
    return AccessTable
        .refusingStaleTransaction(ReceiptWrites.settling(remove, 1), "O papel");
  }
}
