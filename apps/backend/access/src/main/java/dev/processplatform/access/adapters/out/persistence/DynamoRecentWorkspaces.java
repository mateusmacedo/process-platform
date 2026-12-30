package dev.processplatform.access.adapters.out.persistence;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import jakarta.enterprise.context.ApplicationScoped;

import dev.processplatform.access.config.AccessConfig;
import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.RecentWorkspaceList;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.RecentWorkspaces;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.outbox.TransactionActions;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.document.EnhancedDocument;
import software.amazon.awssdk.enhanced.dynamodb.model.GetItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactPutItemEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: a lista mora num item próprio da pessoa, com versão própria, e não
 * disputa a versão do agregado dela. A gravação é condicionada à versão lida e,
 * quando outro pedido grava antes, relê e regrava. A leitura é forte, porque o
 * {@code GET /me} vem logo depois da gravação.
 */
@ApplicationScoped
public class DynamoRecentWorkspaces implements RecentWorkspaces {

  private static final String VERSION = "version";
  private static final String WORKSPACE_IDS = "workspaceIds";
  private static final int LIST_ACTION = 0;
  private static final int RECEIPT_ACTION = 1;
  private static final int RETRIES = 9;
  private static final Duration FIRST_PAUSE = Duration.ofMillis(10);
  private static final Duration LONGEST_PAUSE = Duration.ofMillis(100);
  private static final double JITTER = 0.5;

  private record Stored(RecentWorkspaceList list, long version) {
  }

  private final DynamoDbEnhancedAsyncClient client;
  private final DynamoDbAsyncTable<EnhancedDocument> table;

  DynamoRecentWorkspaces(DynamoDbEnhancedAsyncClient client,
      AccessConfig config) {
    this.client = client;
    this.table = client.table(config.tableName(), AccessTable.DOCUMENTS);
  }

  @Override
  public Uni<RecentWorkspaceList> of(PersonId person) {
    return read(person).map(Stored::list);
  }

  @Override
  public Uni<Void> open(PersonId person, WorkspaceId workspace,
      NewReceipt receipt) {
    return read(person)
        .flatMap(stored -> write(person, stored, workspace, receipt))
        .onFailure(DynamoRecentWorkspaces::lostToAnotherWrite).retry()
        .withBackOff(FIRST_PAUSE, LONGEST_PAUSE).withJitter(JITTER)
        .atMost(RETRIES);
  }

  private Uni<Stored> read(PersonId person) {
    GetItemEnhancedRequest strong = GetItemEnhancedRequest.builder()
        .key(AccessTable.key(AccessTable.person(person),
            AccessTable.RECENT_WORKSPACES))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> table.getItem(strong))
        .map(DynamoRecentWorkspaces::stored);
  }

  private static Stored stored(EnhancedDocument document) {
    if (document == null) {
      return new Stored(RecentWorkspaceList.none(), 0);
    }
    Map<String, AttributeValue> item = document.toMap();
    List<WorkspaceId> ids = item.get(WORKSPACE_IDS).l().stream()
        .map(id -> new WorkspaceId(id.s())).toList();
    return new Stored(new RecentWorkspaceList(ids),
        Long.parseLong(item.get(VERSION).n()));
  }

  private Uni<Void> write(PersonId person, Stored stored,
      WorkspaceId workspace, NewReceipt receipt) {
    TransactPutItemEnhancedRequest<EnhancedDocument> list = put(person,
        stored, workspace);
    Uni<Void> write = Uni.createFrom()
        .completionStage(() -> client.transactWriteItems(request -> request
            .addPutItem(table, list)
            .addPutItem(table, ReceiptWrites.put(receipt))));
    return ReceiptWrites.settling(write, RECEIPT_ACTION)
        .onFailure(DynamoRecentWorkspaces::staleList)
        .transform(failure -> AccessError
            .conflict("O registro está sendo alterado; tente de novo"));
  }

  private static TransactPutItemEnhancedRequest<EnhancedDocument> put(
      PersonId person, Stored stored, WorkspaceId workspace) {
    List<AttributeValue> ids = stored.list().opened(workspace).ids().stream()
        .map(id -> AttributeValue.fromS(id.value())).toList();
    Map<String, AttributeValue> item = Map.of(AccessTable.PARTITION_KEY,
        AttributeValue.fromS(AccessTable.person(person)), AccessTable.SORT_KEY,
        AttributeValue.fromS(AccessTable.RECENT_WORKSPACES), WORKSPACE_IDS,
        AttributeValue.fromL(ids), VERSION,
        AttributeValue.fromN(Long.toString(stored.version() + 1)));
    return TransactPutItemEnhancedRequest.builder(EnhancedDocument.class)
        .item(EnhancedDocument.fromAttributeValueMap(item))
        .conditionExpression(stored.version() == 0
            ? AccessTable.ABSENT
            : AccessTable.versionIs(stored.version()))
        .build();
  }

  private static boolean staleList(Throwable failure) {
    return failure instanceof TransactionCanceledException canceled
        && TransactionActions.refusedAt(canceled, LIST_ACTION);
  }

  private static boolean lostToAnotherWrite(Throwable failure) {
    return failure instanceof AccessError error
        && error.code() == AccessError.Code.CONFLICT;
  }
}
