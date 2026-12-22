package dev.processplatform.access.adapters.out.persistence;

import java.util.List;

import dev.processplatform.access.config.AccessConfig;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Roles;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.DeleteItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;

@ApplicationScoped
public class DynamoRoles implements Roles {

  private final DynamoDbAsyncTable<RoleItem> roles;

  DynamoRoles(DynamoDbEnhancedAsyncClient client, AccessConfig config) {
    this.roles = client.table(config.tableName(),
        TableSchema.fromBean(RoleItem.class));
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
  public Uni<Role> save(WorkspaceId workspace, Role role) {
    Uni<Role> write = Uni.createFrom()
        .completionStage(() -> roles.putItem(RoleItem.of(workspace, role)))
        .replaceWith(new Role(role.id(), role.name(), role.permissions(),
            role.version() + 1));
    return AccessTable.refusingStaleVersion(write, "O papel");
  }

  @Override
  public Uni<Void> delete(WorkspaceId workspace, Role role) {
    DeleteItemEnhancedRequest ifUnchanged = DeleteItemEnhancedRequest.builder()
        .key(AccessTable.key(AccessTable.workspace(workspace),
            AccessTable.ROLE_PREFIX + role.id().value()))
        .conditionExpression(AccessTable.versionIs(role.version())).build();
    Uni<Void> remove = Uni.createFrom()
        .completionStage(() -> roles.deleteItem(ifUnchanged))
        .replaceWithVoid();
    return AccessTable.refusingStaleVersion(remove, "O papel");
  }
}
