package dev.playground.access.adapters.out.persistence;

import dev.playground.access.config.AccessConfig;
import dev.playground.access.core.access.domain.model.Role;
import dev.playground.access.core.access.domain.model.Workspace;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import dev.playground.access.core.access.domain.port.out.Workspaces;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.Page;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactPutItemEnhancedRequest;

/**
 * NOTE: a lista de todos os workspaces sai do índice {@code gsi1}, que o
 * DynamoDB atualiza logo depois da escrita, e não junto dela: um workspace
 * recém-criado pode levar um instante para aparecer.
 */
@ApplicationScoped
public class DynamoWorkspaces implements Workspaces {

  private final DynamoDbEnhancedAsyncClient client;
  private final DynamoDbAsyncTable<WorkspaceItem> workspaces;
  private final DynamoDbAsyncTable<RoleItem> roles;

  DynamoWorkspaces(DynamoDbEnhancedAsyncClient client, AccessConfig config) {
    this.client = client;
    this.workspaces = client.table(config.tableName(),
        TableSchema.fromBean(WorkspaceItem.class));
    this.roles = client.table(config.tableName(),
        TableSchema.fromBean(RoleItem.class));
  }

  @Override
  public Uni<Void> create(Workspace workspace, Role administrator) {
    return Uni.createFrom()
        .completionStage(() -> client.transactWriteItems(request -> request
            .addPutItem(workspaces, ifAbsent(WorkspaceItem.of(workspace)))
            .addPutItem(roles,
                RoleItem.of(workspace.id(), administrator))));
  }

  @Override
  public Uni<Workspace> find(WorkspaceId id) {
    return Uni.createFrom()
        .completionStage(() -> workspaces.getItem(WorkspaceItem.key(id)))
        .onItem().ifNotNull().transform(WorkspaceItem::toWorkspace);
  }

  @Override
  public Uni<List<Workspace>> all() {
    QueryConditional everyWorkspace = QueryConditional
        .keyEqualTo(AccessTable.partition(AccessTable.ALL_WORKSPACES));
    return AccessTable.collect(workspaces.index(AccessTable.INDEX)
        .query(everyWorkspace).flatMapIterable(Page::items),
        WorkspaceItem::toWorkspace);
  }

  private static TransactPutItemEnhancedRequest<WorkspaceItem> ifAbsent(
      WorkspaceItem item) {
    return TransactPutItemEnhancedRequest.builder(WorkspaceItem.class)
        .item(item).conditionExpression(AccessTable.ABSENT).build();
  }
}
