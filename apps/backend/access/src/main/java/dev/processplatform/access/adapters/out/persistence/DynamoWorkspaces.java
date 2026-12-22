package dev.processplatform.access.adapters.out.persistence;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.access.config.AccessConfig;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceDeleted;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Workspaces;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.enhanced.dynamodb.AttributeConverterProvider;
import software.amazon.awssdk.enhanced.dynamodb.AttributeValueType;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.TableMetadata;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.document.DocumentTableSchema;
import software.amazon.awssdk.enhanced.dynamodb.document.EnhancedDocument;
import software.amazon.awssdk.enhanced.dynamodb.model.Page;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactPutItemEnhancedRequest;

/**
 * NOTE: as listas de workspaces saem do índice {@code gsi1}, já por nome, e o
 * DynamoDB atualiza o índice logo depois da escrita, e não junto dela: um
 * workspace recém-criado pode levar um instante para aparecer. O workspace
 * excluído sai do índice ao ser gravado (o item perde as chaves do índice) e
 * {@code find} o trata como inexistente: as leituras de workspace passam por
 * este adaptador e nenhuma delas filtra por conta própria. A exclusão grava o
 * item do workspace e o item de outbox do fato numa {@code TransactWriteItems}
 * do cliente enhanced, que aplica ao workspace o mesmo controle de versão do
 * {@code save}; o item de outbox entra como documento, na forma da lib
 * {@code outbox} (ADR 0032 e ADR 0046).
 */
@ApplicationScoped
public class DynamoWorkspaces implements Workspaces {

  private static final QueryConditional EVERY_WORKSPACE = QueryConditional
      .keyEqualTo(AccessTable.partition(AccessTable.ALL_WORKSPACES));
  private static final DocumentTableSchema OUTBOX_SCHEMA = TableSchema
      .documentSchemaBuilder()
      .addIndexPartitionKey(TableMetadata.primaryIndexName(),
          AccessTable.PARTITION_KEY, AttributeValueType.S)
      .addIndexSortKey(TableMetadata.primaryIndexName(), AccessTable.SORT_KEY,
          AttributeValueType.S)
      .attributeConverterProviders(AttributeConverterProvider.defaultProvider())
      .build();

  private final DynamoDbEnhancedAsyncClient client;
  private final DynamoDbAsyncTable<WorkspaceItem> workspaces;
  private final DynamoDbAsyncTable<RoleItem> roles;
  private final DynamoDbAsyncTable<EnhancedDocument> outbox;
  private final WorkspaceOutbox events;

  DynamoWorkspaces(DynamoDbEnhancedAsyncClient client, AccessConfig config,
      WorkspaceOutbox events) {
    this.client = client;
    this.workspaces = client.table(config.tableName(),
        TableSchema.fromBean(WorkspaceItem.class));
    this.roles = client.table(config.tableName(),
        TableSchema.fromBean(RoleItem.class));
    this.outbox = client.table(config.tableName(), OUTBOX_SCHEMA);
    this.events = events;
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
        .onItem().ifNotNull().transform(WorkspaceItem::toWorkspace)
        .onItem().transform(DynamoWorkspaces::unlessDeleted);
  }

  @Override
  public Uni<Workspace> save(Workspace workspace) {
    Uni<Workspace> write = Uni.createFrom()
        .completionStage(
            () -> workspaces.putItem(WorkspaceItem.of(workspace)))
        .replaceWith(new Workspace(workspace.id(), workspace.name(),
            workspace.version() + 1, workspace.deleted()));
    return AccessTable.refusingStaleVersion(write, "O espaço");
  }

  @Override
  public Uni<Workspace> delete(Workspace deleted, WorkspaceDeleted fact) {
    long newVersion = deleted.version() + 1;
    EnhancedDocument event = EnhancedDocument
        .fromAttributeValueMap(events.deletionItem(fact, newVersion));
    Uni<Workspace> write = Uni.createFrom()
        .completionStage(() -> client.transactWriteItems(request -> request
            .addPutItem(workspaces, WorkspaceItem.of(deleted))
            .addPutItem(outbox, event)))
        .replaceWith(new Workspace(deleted.id(), deleted.name(), newVersion,
            deleted.deleted()));
    return AccessTable.refusingStaleTransaction(write, "O espaço");
  }

  @Override
  public Uni<List<Workspace>> all() {
    return AccessTable.collect(workspaces.index(AccessTable.INDEX)
        .query(EVERY_WORKSPACE).flatMapIterable(Page::items),
        WorkspaceItem::toWorkspace);
  }

  @Override
  public Uni<Results> list(Listing listing) {
    return firstPage(listing).map(page -> new Results(
        page.items().stream().map(WorkspaceItem::toWorkspace).toList(),
        WorkspacesCursor.encode(page.lastEvaluatedKey())));
  }

  private Uni<Page<WorkspaceItem>> firstPage(Listing listing) {
    return Uni.createFrom().completionStage(() -> {
      QueryEnhancedRequest request = QueryEnhancedRequest.builder()
          .queryConditional(EVERY_WORKSPACE).limit(listing.limit())
          .exclusiveStartKey(WorkspacesCursor.decode(listing.cursor()))
          .build();
      List<Page<WorkspaceItem>> pages = new ArrayList<>(1);
      return workspaces.index(AccessTable.INDEX).query(request).limit(1)
          .subscribe(pages::add).thenApply(done -> pages.get(0));
    });
  }

  private static Workspace unlessDeleted(Workspace workspace) {
    return workspace == null || workspace.deleted() ? null : workspace;
  }

  private static TransactPutItemEnhancedRequest<WorkspaceItem> ifAbsent(
      WorkspaceItem item) {
    return TransactPutItemEnhancedRequest.builder(WorkspaceItem.class)
        .item(item).conditionExpression(AccessTable.ABSENT).build();
  }
}
