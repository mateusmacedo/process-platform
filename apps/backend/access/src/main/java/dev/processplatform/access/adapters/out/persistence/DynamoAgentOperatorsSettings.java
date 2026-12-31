package dev.processplatform.access.adapters.out.persistence;

import dev.processplatform.access.config.AccessConfig;
import dev.processplatform.access.core.domain.model.AgentOperators;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.AgentOperatorsSettings;
import dev.processplatform.idempotency.NewReceipt;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.document.EnhancedDocument;
import software.amazon.awssdk.enhanced.dynamodb.model.GetItemEnhancedRequest;

/** NOTE: a chave e o recibo vão juntos; a primeira ação é a da chave. */
@ApplicationScoped
public class DynamoAgentOperatorsSettings implements AgentOperatorsSettings {

  private static final String WHAT = "A chave dos agentes";

  private final DynamoDbEnhancedAsyncClient client;
  private final DynamoDbAsyncTable<AgentOperatorsItem> settingsItems;
  private final DynamoDbAsyncTable<EnhancedDocument> receipts;

  DynamoAgentOperatorsSettings(DynamoDbEnhancedAsyncClient client,
      AccessConfig config) {
    this.client = client;
    this.settingsItems = client.table(config.tableName(),
        TableSchema.fromBean(AgentOperatorsItem.class));
    this.receipts = client.table(config.tableName(), AccessTable.DOCUMENTS);
  }

  @Override
  public Uni<AgentOperators> find(WorkspaceId workspace) {
    GetItemEnhancedRequest strong = GetItemEnhancedRequest.builder()
        .key(AgentOperatorsItem.key(workspace)).consistentRead(true).build();
    return Uni.createFrom()
        .completionStage(() -> settingsItems.getItem(strong))
        .map(item -> item == null
            ? AgentOperators.neverSaved()
            : item.toSettings());
  }

  @Override
  public Uni<AgentOperators> save(WorkspaceId workspace,
      AgentOperators settings, NewReceipt receipt) {
    Uni<AgentOperators> write = Uni.createFrom()
        .completionStage(() -> client.transactWriteItems(request -> request
            .addPutItem(settingsItems,
                AgentOperatorsItem.of(workspace, settings))
            .addPutItem(receipts, ReceiptWrites.put(receipt))))
        .replaceWith(settings.savedAs(settings.version() + 1));
    return AccessTable.refusingStaleTransaction(
        ReceiptWrites.settlingReceipt(write, 1), WHAT);
  }
}
