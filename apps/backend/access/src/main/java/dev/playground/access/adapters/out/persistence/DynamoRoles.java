package dev.playground.access.adapters.out.persistence;

import dev.playground.access.config.AccessConfig;
import dev.playground.access.core.access.domain.model.Role;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import dev.playground.access.core.access.domain.port.out.Roles;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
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
}
