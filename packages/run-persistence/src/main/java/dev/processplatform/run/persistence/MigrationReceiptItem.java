package dev.processplatform.run.persistence;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.idempotency.Receipts;
import dev.processplatform.outbox.IdempotencyRecord;
import dev.processplatform.run.core.application.service.MigrationBatchView;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

/**
 * O recibo de uma gravação de migração: na partição da chave do autor, com a
 * imagem do plano, do lote ou da resposta do cancelamento.
 */
final class MigrationReceiptItem {

  private static final String SORT_KEY = "MIGRATION";
  private static final String PLAN = "plan";
  private static final String BATCH = "batch";
  private static final String VIEW = "view";
  private static final String ITEMS = "items";

  private MigrationReceiptItem() {
  }

  static Map<String, AttributeValue> key(ReceiptScope scope) {
    int separator = scope.owner().indexOf('/');
    return RunTable.keyOf(
        RunTable.receipt(
            new WorkspaceId(scope.owner().substring(0, separator)),
            RunTable.actor(scope.owner().substring(separator + 1)),
            new IdempotencyKey(scope.key().value())),
        SORT_KEY);
  }

  static PutItemRequest.Builder put(String table, NewReceipt receipt,
      Instant at) {
    WorkspaceId workspace = new WorkspaceId(receipt.scope().owner()
        .substring(0, receipt.scope().owner().indexOf('/')));
    Map<String, AttributeValue> item = IdempotencyRecord.item(
        key(receipt.scope()), receipt.requestHash(), kindOf(receipt.result()),
        imageOf(workspace, receipt.result()),
        at.plus(Receipts.DEFAULT_LIFETIME));
    return PutItemRequest.builder().tableName(table).item(item);
  }

  static Receipt toReceipt(Map<String, AttributeValue> item) {
    return new Receipt(IdempotencyRecord.requestHash(item),
        resultOf(IdempotencyRecord.outcome(item),
            IdempotencyRecord.keptResult(item)));
  }

  private static String kindOf(Object result) {
    if (result instanceof MigrationPlan) {
      return PLAN;
    }
    return result instanceof MigrationBatch ? BATCH : VIEW;
  }

  private static Map<String, AttributeValue> imageOf(WorkspaceId workspace,
      Object result) {
    if (result instanceof MigrationPlan plan) {
      return MigrationItems.planImage(workspace, plan);
    }
    if (result instanceof MigrationBatch batch) {
      return MigrationItems.batchImage(workspace, batch);
    }
    MigrationBatchView view = (MigrationBatchView) result;
    Map<String, AttributeValue> image = new HashMap<>(
        MigrationItems.batchImage(workspace, view.batch()));
    image.put(ITEMS,
        RunTable.text(JsonText.write(MigrationViewImage.of(view))));
    return image;
  }

  private static Object resultOf(String kind,
      Map<String, AttributeValue> image) {
    if (PLAN.equals(kind)) {
      return MigrationItems.planOf(image);
    }
    if (BATCH.equals(kind)) {
      return MigrationItems.batchOf(image);
    }
    if (VIEW.equals(kind)) {
      return JsonText.read(image.get(ITEMS).s(), MigrationViewImage.class)
          .toView(MigrationItems.batchOf(image));
    }
    throw new IllegalStateException(
        "tipo de recibo desconhecido no item gravado: " + kind);
  }
}
