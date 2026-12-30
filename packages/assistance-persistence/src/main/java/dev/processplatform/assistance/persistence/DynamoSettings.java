package dev.processplatform.assistance.persistence;

import java.util.Map;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.SettingsStore;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.Put;

/** A configuração de cada espaço no DynamoDB, um item por espaço. */
@ApplicationScoped
public class DynamoSettings implements SettingsStore {

  private final DynamoDbAsyncClient dynamo;
  private final TableName table;

  public DynamoSettings(DynamoDbAsyncClient dynamo, TableName table) {
    this.dynamo = dynamo;
    this.table = table;
  }

  /**
   * WHY: a leitura é forte porque desligar a chave vale já no pedido seguinte.
   */
  @Override
  public Uni<AssistanceSettings> of(WorkspaceId workspace) {
    GetItemRequest request = GetItemRequest.builder().tableName(table.value())
        .key(AssistanceTable.settingsKey(workspace)).consistentRead(true)
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? SettingsItems.toSettings(workspace, response.item())
            : AssistanceSettings.untouched(workspace));
  }

  @Override
  public Uni<Receipt> receiptOf(WorkspaceId workspace, ReceiptScope scope) {
    GetItemRequest request = GetItemRequest.builder().tableName(table.value())
        .key(AssistanceTable.receiptKey(workspace, scope)).consistentRead(true)
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? SettingsItems.toReceipt(workspace, response.item())
            : null);
  }

  @Override
  public Uni<Void> save(AssistanceSettings changed, NewReceipt receipt) {
    Put kept = Put.builder().tableName(table.value())
        .item(SettingsItems.receipt(changed, receipt))
        .conditionExpression("attribute_not_exists(pk)").build();
    return OpenWorkspaceWrites
        .put(dynamo, table, changed.workspace(), settingsPut(changed), kept)
        .invoke(DynamoSettings::requireWritten).replaceWithVoid();
  }

  private Put settingsPut(AssistanceSettings changed) {
    Put.Builder put = Put.builder().tableName(table.value())
        .item(SettingsItems.of(changed));
    long previous = changed.revision() - 1;
    if (previous == 0) {
      put.conditionExpression("attribute_not_exists(pk)");
    } else {
      put.conditionExpression("#revision = :previous")
          .expressionAttributeNames(
              Map.of("#revision", SettingsItems.REVISION))
          .expressionAttributeValues(
              Map.of(":previous", AssistanceTable.number(previous)));
    }
    return put.build();
  }

  private static void requireWritten(OpenWorkspaceWrites.Outcome outcome) {
    if (outcome == OpenWorkspaceWrites.Outcome.WORKSPACE_CLOSED) {
      throw AssistanceError.workspaceDeleted();
    }
    if (outcome == OpenWorkspaceWrites.Outcome.ITEM_REFUSED) {
      throw AssistanceError.preconditionFailed();
    }
  }
}
